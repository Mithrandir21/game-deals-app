#!/usr/bin/env python3
"""Pushes the App Store listing in store/ios/ to App Store Connect.

    python3 store/ios/push_listing.py --version 1.3.0                 # dry run: shows what would change
    python3 store/ios/push_listing.py --version 1.3.0 --apply         # writes it
    python3 store/ios/push_listing.py --version 1.3.0 --apply --screenshots

It never submits for review; that stays a click in App Store Connect. See store/ios/README.md for
what it covers, what stays manual, and the credentials it reads.
"""
import argparse
import hashlib
import json
import os
import plistlib
import re
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
METADATA = HERE / "metadata"
LOCALE = "en-US"
INFO_PLIST = ROOT / "iosApp" / "iosApp" / "Info.plist"
WHATSNEW = ROOT / "whatsnew" / "whatsnew-en-US"
REVIEW_NOTES = HERE / "review" / "notes.txt"
REVIEW_CONTACT = HERE / "review" / "contact.local.json"
AGE_RATING = HERE / "age_rating.json"

# Screenshots live on the orphan store-assets branch, so the PNGs stay out of the code history.
SCREENSHOTS_REF = "origin/store-assets"
SCREENSHOTS_PATH = "ios/screenshots/6.9/captioned"
# App Store Connect files 6.9" iPhone screenshots (1320x2868) under the 6.7" display type.
SCREENSHOT_DISPLAY_TYPE = "APP_IPHONE_67"

# App Store Connect's limits, in characters.
LIMITS = {
    "name": 30,
    "subtitle": 30,
    "promotional_text": 170,
    "keywords": 100,
    "description": 4000,
    "whats_new": 4000,
    "review_notes": 4000,
}

# A version in one of these states can still be edited.
EDITABLE_STATES = {
    "PREPARE_FOR_SUBMISSION",
    "DEVELOPER_REJECTED",
    "REJECTED",
    "METADATA_REJECTED",
    "INVALID_BINARY",
    # Added to a review submission that hasn't been sent yet.
    "READY_FOR_REVIEW",
}
# A version that reached one of these has been on the store, so later versions get What's New.
RELEASED_STATES = {"READY_FOR_SALE", "READY_FOR_DISTRIBUTION", "REMOVED_FROM_SALE", "DEVELOPER_REMOVED_FROM_SALE", "REPLACED_WITH_NEW_VERSION"}

API = "https://api.appstoreconnect.apple.com"


class ListingError(Exception):
    pass


# ---------------------------------------------------------------------------------------------
# Local listing


def read_text(path):
    """A metadata file's text without its trailing newline, or None when the file is absent."""
    if not path.exists():
        return None
    return path.read_text(encoding="utf-8").rstrip("\n")


def build_number(version):
    """Same as CI's derive-version: major*10000 + minor*100 + patch."""
    match = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", version)
    if not match:
        raise ListingError(f"version must look like 1.3.0, got {version!r}")
    major, minor, patch = (int(part) for part in match.groups())
    if minor >= 100 or patch >= 100:
        raise ListingError("minor and patch must each be below 100")
    return str(major * 10000 + minor * 100 + patch)


def load_listing(metadata_dir=METADATA, whatsnew=WHATSNEW, review_notes=REVIEW_NOTES, age_rating=AGE_RATING):
    loc = metadata_dir / LOCALE
    listing = {
        "name": read_text(loc / "name.txt"),
        "subtitle": read_text(loc / "subtitle.txt"),
        "privacy_url": read_text(loc / "privacy_url.txt"),
        "description": read_text(loc / "description.txt"),
        "keywords": read_text(loc / "keywords.txt"),
        "promotional_text": read_text(loc / "promotional_text.txt"),
        "support_url": read_text(loc / "support_url.txt"),
        "marketing_url": read_text(loc / "marketing_url.txt"),
        "whats_new": read_text(whatsnew),
        "copyright": read_text(metadata_dir / "copyright.txt"),
        "primary_category": read_text(metadata_dir / "primary_category.txt"),
        "secondary_category": read_text(metadata_dir / "secondary_category.txt"),
        "review_notes": read_text(review_notes),
        "age_rating": json.loads(age_rating.read_text(encoding="utf-8")),
    }
    validate(listing)
    return listing


def validate(listing):
    problems = []
    for field in ("name", "description", "keywords", "support_url", "privacy_url", "copyright", "primary_category"):
        if not listing.get(field):
            problems.append(f"{field} is required")
    for field, limit in LIMITS.items():
        value = listing.get(field)
        if value and len(value) > limit:
            problems.append(f"{field} is {len(value)} characters, over the {limit} limit")
    for field in ("support_url", "privacy_url", "marketing_url"):
        value = listing.get(field)
        if value and not value.startswith("https://"):
            problems.append(f"{field} must be an https:// URL")
    keywords = listing.get("keywords") or ""
    if ", " in keywords:
        problems.append("keywords: drop the spaces after commas, they count against the 100 characters")
    if problems:
        raise ListingError("listing problems:\n  " + "\n  ".join(problems))


def app_store_id():
    with INFO_PLIST.open("rb") as handle:
        return plistlib.load(handle)["AppStoreId"]


def load_screenshots(ref=SCREENSHOTS_REF, path=SCREENSHOTS_PATH):
    """(file name, bytes) for each PNG at ref:path, in file-name order."""
    names = subprocess.run(
        ["git", "-C", str(ROOT), "ls-tree", "--name-only", f"{ref}:{path}"],
        check=True, capture_output=True, text=True,
    ).stdout.split()
    pngs = sorted(name for name in names if name.endswith(".png"))
    if not pngs:
        raise ListingError(f"no PNGs at {ref}:{path} (run `git fetch origin store-assets` first?)")
    return [
        (name, subprocess.run(["git", "-C", str(ROOT), "show", f"{ref}:{path}/{name}"], check=True, capture_output=True).stdout)
        for name in pngs
    ]


# ---------------------------------------------------------------------------------------------
# App Store Connect API


class Asc:
    def __init__(self, key_id, issuer_id, private_key):
        import jwt  # PyJWT, with the cryptography package for ES256
        import requests

        self._jwt = jwt
        self._http = requests.Session()
        self._key_id = key_id
        self._issuer_id = issuer_id
        self._private_key = private_key
        self._token = None
        self._token_expiry = 0

    def _auth(self):
        now = int(time.time())
        if now > self._token_expiry - 60:
            self._token_expiry = now + 15 * 60
            self._token = self._jwt.encode(
                {"iss": self._issuer_id, "iat": now, "exp": self._token_expiry, "aud": "appstoreconnect-v1"},
                self._private_key, algorithm="ES256", headers={"kid": self._key_id, "typ": "JWT"},
            )
        return {"Authorization": f"Bearer {self._token}"}

    def call(self, method, path, params=None, body=None):
        url = path if path.startswith("https://") else API + path
        response = self._http.request(method, url, params=params, json=body, headers=self._auth(), timeout=60)
        if response.status_code >= 400:
            try:
                errors = response.json().get("errors", [])
                detail = "; ".join(f"{e.get('title')}: {e.get('detail')}" for e in errors)
            except ValueError:
                detail = response.text[:500]
            raise ListingError(f"{method} {path} failed ({response.status_code}): {detail}")
        return response.json() if response.content else None

    def get(self, path, params=None):
        return self.call("GET", path, params=params)

    def get_data_or_none(self, path):
        """The resource's data, or None when there isn't one yet (an empty to-one, or a 404)."""
        try:
            return (self.get(path) or {}).get("data")
        except ListingError as error:
            if "(404)" in str(error):
                return None
            raise

    def get_all(self, path, params=None):
        page = self.get(path, params)
        items = list(page["data"])
        while page.get("links", {}).get("next"):
            page = self.get(page["links"]["next"])
            items.extend(page["data"])
        return items

    def upload(self, operation, chunk):
        headers = {h["name"]: h["value"] for h in operation.get("requestHeaders", [])}
        response = self._http.request(operation["method"], operation["url"], data=chunk, headers=headers, timeout=120)
        if response.status_code >= 400:
            raise ListingError(f"screenshot upload failed ({response.status_code}): {response.text[:300]}")


def resource(type_, attributes=None, id_=None, relationships=None):
    data = {"type": type_}
    if id_:
        data["id"] = id_
    if attributes:
        data["attributes"] = attributes
    if relationships:
        data["relationships"] = relationships
    return {"data": data}


def to_one(type_, id_):
    return {"data": {"type": type_, "id": id_}}


# ---------------------------------------------------------------------------------------------
# Sync


class Pusher:
    def __init__(self, asc, app_id, apply):
        self.asc = asc
        self.app_id = app_id
        self.apply = apply

    def note(self, message):
        print(("  " if self.apply else "  would ") + message)

    def changes(self, current, desired):
        """The desired attributes that differ from current. None in desired means leave it alone."""
        return {k: v for k, v in desired.items() if v is not None and current.get(k) != v}

    def patch(self, type_, id_, current, desired, label):
        changed = self.changes(current, desired)
        for key, value in changed.items():
            shown = value if not isinstance(value, str) or len(value) <= 60 else value[:57] + "..."
            self.note(f"set {label} {key}: {shown!r}")
        if changed and self.apply:
            self.asc.call("PATCH", f"/v1/{type_}/{id_}", body=resource(type_, changed, id_))
        return changed

    # -- app ---------------------------------------------------------------------------------

    def sync_app(self):
        app = self.asc.get(f"/v1/apps/{self.app_id}")["data"]
        print(f"App: {app['attributes']['name']} ({app['attributes']['bundleId']})")
        self.patch("apps", self.app_id, app["attributes"], {"contentRightsDeclaration": "USES_THIRD_PARTY_CONTENT"}, "app")

    def editable_app_info(self):
        infos = self.asc.get_all(f"/v1/apps/{self.app_id}/appInfos")
        for info in infos:
            state = info["attributes"].get("state") or info["attributes"].get("appStoreState")
            if state not in {"READY_FOR_DISTRIBUTION", "READY_FOR_SALE", "REPLACED_WITH_NEW_INFO"}:
                return info
        raise ListingError("no editable app info; create the new version in App Store Connect first")

    def sync_app_info(self, listing):
        info = self.editable_app_info()
        info_id = info["id"]
        print("App information")

        current = self.asc.get(f"/v1/appInfos/{info_id}", {"include": "primaryCategory,secondaryCategory"})["data"]
        rels = current.get("relationships", {})
        relationships = {}
        for key in ("primaryCategory", "secondaryCategory"):
            wanted = listing["primary_category" if key == "primaryCategory" else "secondary_category"]
            have = (rels.get(key, {}).get("data") or {}).get("id")
            if wanted and wanted != have:
                self.note(f"set {key}: {have} -> {wanted}")
                relationships[key] = to_one("appCategories", wanted)
        if relationships and self.apply:
            self.asc.call("PATCH", f"/v1/appInfos/{info_id}", body=resource("appInfos", id_=info_id, relationships=relationships))

        desired = {"name": listing["name"], "subtitle": listing["subtitle"], "privacyPolicyUrl": listing["privacy_url"]}
        localizations = self.asc.get_all(f"/v1/appInfos/{info_id}/appInfoLocalizations")
        loc = next((l for l in localizations if l["attributes"]["locale"] == LOCALE), None)
        if loc:
            self.patch("appInfoLocalizations", loc["id"], loc["attributes"], desired, LOCALE)
        else:
            self.note(f"create the {LOCALE} app information")
            if self.apply:
                self.asc.call("POST", "/v1/appInfoLocalizations", body=resource(
                    "appInfoLocalizations", {"locale": LOCALE, **desired},
                    relationships={"appInfo": to_one("appInfos", info_id)}))

        self.sync_age_rating(info_id, listing["age_rating"])

    def sync_age_rating(self, info_id, answers):
        declaration = self.asc.get(f"/v1/appInfos/{info_id}/ageRatingDeclaration")["data"]
        known = declaration["attributes"]
        unknown = sorted(set(answers) - set(known))
        if unknown:
            raise ListingError(
                "age_rating.json has questions App Store Connect doesn't know: " + ", ".join(unknown)
                + "\n  It knows: " + ", ".join(sorted(known)))
        unanswered = sorted(k for k, v in known.items() if v is None and k not in answers
                            and k not in {"kidsAgeBand", "ageRatingOverride", "ageRatingOverrideV2", "koreaAgeRatingOverride",
                                          "developerAgeRatingInfoUrl", "seventeenPlus", "gracRatingClassificationNumber",
                                          # Only asked when socialMedia is true.
                                          "socialMediaAgeRestricted"})
        if unanswered:
            print("  note: age rating questions left unanswered: " + ", ".join(unanswered))
        self.patch("ageRatingDeclarations", declaration["id"], known, answers, "age rating")

    # -- version -----------------------------------------------------------------------------

    def find_version(self, version, copyright_):
        versions = self.asc.get_all(f"/v1/apps/{self.app_id}/appStoreVersions", {"filter[platform]": "IOS"})

        def state(v):
            return v["attributes"].get("appVersionState") or v["attributes"].get("appStoreState")

        first_release = not any(state(v) in RELEASED_STATES for v in versions)
        in_flight = [v for v in versions if state(v) not in EDITABLE_STATES | RELEASED_STATES]
        if in_flight:
            v = in_flight[0]
            raise ListingError(f"version {v['attributes']['versionString']} is {state(v)}, so it can't be edited; "
                               "wait until it is released or rejected, or withdraw it in App Store Connect")
        editable = next((v for v in versions if state(v) in EDITABLE_STATES), None)
        print(f"Version {version}" + (" (first release)" if first_release else ""))
        if editable is None:
            self.note(f"create version {version}")
            if not self.apply:
                return None, first_release
            created = self.asc.call("POST", "/v1/appStoreVersions", body=resource(
                "appStoreVersions", {"platform": "IOS", "versionString": version, "releaseType": "MANUAL", "copyright": copyright_},
                relationships={"app": to_one("apps", self.app_id)}))
            return created["data"], first_release
        self.patch("appStoreVersions", editable["id"], editable["attributes"],
                   {"versionString": version, "releaseType": "MANUAL", "copyright": copyright_}, "version")
        return editable, first_release

    def sync_version_text(self, version_id, listing, first_release):
        desired = {
            "description": listing["description"],
            "keywords": listing["keywords"],
            "promotionalText": listing["promotional_text"],
            "supportUrl": listing["support_url"],
            "marketingUrl": listing["marketing_url"],
            # App Store Connect refuses What's New on an app's first version.
            "whatsNew": None if first_release else listing["whats_new"],
        }
        localizations = self.asc.get_all(f"/v1/appStoreVersions/{version_id}/appStoreVersionLocalizations")
        loc = next((l for l in localizations if l["attributes"]["locale"] == LOCALE), None)
        if loc:
            self.patch("appStoreVersionLocalizations", loc["id"], loc["attributes"], desired, LOCALE)
            return loc["id"]
        self.note(f"create the {LOCALE} version text")
        if not self.apply:
            return None
        created = self.asc.call("POST", "/v1/appStoreVersionLocalizations", body=resource(
            "appStoreVersionLocalizations", {"locale": LOCALE, **{k: v for k, v in desired.items() if v is not None}},
            relationships={"appStoreVersion": to_one("appStoreVersions", version_id)}))
        return created["data"]["id"]

    def sync_build(self, version_id, version):
        number = build_number(version)
        builds = self.asc.get("/v1/builds", {
            "filter[app]": self.app_id, "filter[version]": number, "filter[preReleaseVersion.version]": version})["data"]
        if not builds:
            print(f"  note: build {version} ({number}) isn't in App Store Connect yet; attach it once it has processed")
            return
        build = builds[0]
        if build["attributes"].get("processingState") != "VALID":
            print(f"  note: build {number} is {build['attributes'].get('processingState')}; attach it once it is VALID")
            return
        attached = self.asc.get_data_or_none(f"/v1/appStoreVersions/{version_id}/relationships/build")
        if attached and attached["id"] == build["id"]:
            return
        self.note(f"attach build {number}")
        if self.apply:
            self.asc.call("PATCH", f"/v1/appStoreVersions/{version_id}/relationships/build", body=to_one("builds", build["id"]))

    def sync_review(self, version_id, notes, contact_path=REVIEW_CONTACT):
        if not contact_path.exists():
            print(f"  note: no {contact_path.name}, so review contact and demo account are left as they are")
            contact = {}
        else:
            # A blank field means "not filled in yet", so it leaves App Store Connect's value alone.
            contact = {k: v for k, v in json.loads(contact_path.read_text(encoding="utf-8")).items() if v}
        desired = {**contact, "notes": notes}
        if contact.get("demoAccountName"):
            desired["demoAccountRequired"] = True
        current = self.asc.get_data_or_none(f"/v1/appStoreVersions/{version_id}/appStoreReviewDetail")
        if current:
            shown = {k: ("<hidden>" if k == "demoAccountPassword" else v) for k, v in desired.items()}
            changed = self.changes(current["attributes"], desired)
            for key in changed:
                self.note(f"set review {key}: {shown[key]!r}"[:120])
            if changed and self.apply:
                self.asc.call("PATCH", f"/v1/appStoreReviewDetails/{current['id']}",
                              body=resource("appStoreReviewDetails", changed, current["id"]))
            return
        missing = [k for k in ("contactFirstName", "contactLastName", "contactPhone") if not desired.get(k)]
        if missing:
            print(f"  note: App Review information needs {', '.join(missing)} in {contact_path.name} (phone as +44 ...)")
            return
        self.note("create the App Review information")
        if self.apply:
            self.asc.call("POST", "/v1/appStoreReviewDetails", body=resource(
                "appStoreReviewDetails", desired, relationships={"appStoreVersion": to_one("appStoreVersions", version_id)}))

    # -- screenshots -------------------------------------------------------------------------

    def sync_screenshots(self, localization_id, screenshots):
        print(f"Screenshots ({SCREENSHOT_DISPLAY_TYPE}, {len(screenshots)} files)")
        wanted = [(name, hashlib.md5(data).hexdigest()) for name, data in screenshots]
        sets = self.asc.get_all(f"/v1/appStoreVersionLocalizations/{localization_id}/appScreenshotSets") if localization_id else []
        shot_set = next((s for s in sets if s["attributes"]["screenshotDisplayType"] == SCREENSHOT_DISPLAY_TYPE), None)
        existing = self.asc.get_all(f"/v1/appScreenshotSets/{shot_set['id']}/appScreenshots") if shot_set else []
        have = [(s["attributes"]["fileName"], s["attributes"].get("sourceFileChecksum")) for s in existing]
        if have == wanted:
            return
        if existing:
            self.note(f"replace the {len(existing)} screenshots already there")
        for name, _ in wanted:
            self.note(f"upload {name}")
        if not self.apply:
            return

        if shot_set is None:
            shot_set = self.asc.call("POST", "/v1/appScreenshotSets", body=resource(
                "appScreenshotSets", {"screenshotDisplayType": SCREENSHOT_DISPLAY_TYPE},
                relationships={"appStoreVersionLocalization": to_one("appStoreVersionLocalizations", localization_id)}))["data"]
        for shot in existing:
            self.asc.call("DELETE", f"/v1/appScreenshots/{shot['id']}")

        uploaded = []
        for name, data in screenshots:
            reserved = self.asc.call("POST", "/v1/appScreenshots", body=resource(
                "appScreenshots", {"fileName": name, "fileSize": len(data)},
                relationships={"appScreenshotSet": to_one("appScreenshotSets", shot_set["id"])}))["data"]
            for operation in reserved["attributes"]["uploadOperations"]:
                offset, length = operation["offset"], operation["length"]
                self.asc.upload(operation, data[offset:offset + length])
            self.asc.call("PATCH", f"/v1/appScreenshots/{reserved['id']}", body=resource(
                "appScreenshots", {"uploaded": True, "sourceFileChecksum": hashlib.md5(data).hexdigest()}, reserved["id"]))
            uploaded.append((name, reserved["id"]))

        for name, shot_id in uploaded:
            self.wait_for_screenshot(name, shot_id)
        self.asc.call("PATCH", f"/v1/appScreenshotSets/{shot_set['id']}/relationships/appScreenshots",
                      body={"data": [{"type": "appScreenshots", "id": shot_id} for _, shot_id in uploaded]})

    def wait_for_screenshot(self, name, shot_id, timeout=180):
        deadline = time.time() + timeout
        while True:
            delivery = self.asc.get(f"/v1/appScreenshots/{shot_id}")["data"]["attributes"].get("assetDeliveryState") or {}
            state = delivery.get("state")
            if state == "COMPLETE":
                return
            if state == "FAILED":
                errors = "; ".join(e.get("description", "") for e in delivery.get("errors", []))
                raise ListingError(f"App Store Connect rejected {name}: {errors}")
            if time.time() > deadline:
                raise ListingError(f"{name} still processing after {timeout}s ({state}); check App Store Connect")
            time.sleep(3)


def credentials():
    missing = [name for name in ("ASC_KEY_ID", "ASC_ISSUER_ID", "ASC_KEY_PATH") if not os.environ.get(name)]
    if missing:
        raise ListingError("set " + ", ".join(missing) + " (see store/ios/README.md)")
    key = Path(os.environ["ASC_KEY_PATH"]).expanduser().read_text()
    return os.environ["ASC_KEY_ID"], os.environ["ASC_ISSUER_ID"], key


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--version", required=True, help="the App Store version, e.g. 1.3.0 (its build is derived like CI does)")
    parser.add_argument("--apply", action="store_true", help="write the changes; without it, only show them")
    parser.add_argument("--screenshots", action="store_true", help=f"also sync screenshots from {SCREENSHOTS_REF}")
    args = parser.parse_args(argv)

    try:
        listing = load_listing()
        build_number(args.version)
        screenshots = load_screenshots() if args.screenshots else None
        pusher = Pusher(Asc(*credentials()), app_store_id(), args.apply)
        print("Applying changes" if args.apply else "Dry run: nothing is written (add --apply)")

        pusher.sync_app()
        pusher.sync_app_info(listing)
        version, first_release = pusher.find_version(args.version, listing["copyright"])
        version_id = version["id"] if version else None
        localization_id = pusher.sync_version_text(version_id, listing, first_release) if version_id else None
        if version_id:
            pusher.sync_build(version_id, args.version)
            pusher.sync_review(version_id, listing["review_notes"])
        if screenshots is not None:
            pusher.sync_screenshots(localization_id, screenshots)
        print("Done." if args.apply else "Dry run finished.")
        print("Still manual in App Store Connect: App Privacy, Pricing and Availability, and Add for Review.")
    except ListingError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())

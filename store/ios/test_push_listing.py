"""python3 -m unittest discover -s store/ios"""
import io
import json
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path

import push_listing as pl


class ListingFilesTest(unittest.TestCase):
    def test_committed_listing_is_within_app_store_limits(self):
        listing = pl.load_listing()
        self.assertEqual(listing["name"], "Game Deals and Giveaways")
        self.assertLessEqual(len(listing["keywords"]), 100)

    def test_app_store_id_comes_from_info_plist(self):
        self.assertEqual(pl.app_store_id(), "6818586859")

    def test_build_number_matches_ci(self):
        self.assertEqual(pl.build_number("1.3.0"), "10300")
        self.assertEqual(pl.build_number("2.10.7"), "21007")
        with self.assertRaises(pl.ListingError):
            pl.build_number("1.3")
        with self.assertRaises(pl.ListingError):
            pl.build_number("1.100.0")

    def test_validate_reports_every_problem(self):
        listing = pl.load_listing()
        listing.update(subtitle="x" * 31, keywords="a, b", support_url="http://example.com")
        with self.assertRaises(pl.ListingError) as caught:
            pl.validate(listing)
        message = str(caught.exception)
        self.assertIn("subtitle is 31 characters", message)
        self.assertIn("spaces after commas", message)
        self.assertIn("support_url must be an https:// URL", message)

    def test_missing_optional_file_reads_as_none(self):
        self.assertIsNone(pl.read_text(Path("/nonexistent/marketing_url.txt")))


class FakeAsc:
    """Answers the reads a first-version push makes and records every write."""

    def __init__(self, age_rating_keys):
        self.writes = []
        self.age_rating = {key: None for key in age_rating_keys}

    def get(self, path, params=None):
        responses = {
            "/v1/apps/1": {"data": {"id": "1", "attributes": {"name": "Game Deals and Giveaways", "bundleId": "b",
                                                              "contentRightsDeclaration": None}}},
            "/v1/appInfos/info": {"data": {"id": "info", "relationships": {}}},
            "/v1/appInfos/info/ageRatingDeclaration": {"data": {"id": "age", "attributes": self.age_rating}},
            "/v1/builds": {"data": [{"id": "build", "attributes": {"processingState": "VALID"}}]},
        }
        return responses[path]

    def get_all(self, path, params=None):
        responses = {
            "/v1/apps/1/appInfos": [{"id": "info", "attributes": {"state": "PREPARE_FOR_SUBMISSION"}}],
            "/v1/appInfos/info/appInfoLocalizations": [{"id": "infoloc", "attributes": {"locale": "en-US", "name": "Game Deals and Giveaways"}}],
            "/v1/apps/1/appStoreVersions": [{"id": "ver", "attributes": {"appVersionState": "PREPARE_FOR_SUBMISSION", "versionString": "1.0"}}],
            "/v1/appStoreVersions/ver/appStoreVersionLocalizations": [{"id": "verloc", "attributes": {"locale": "en-US"}}],
        }
        return responses[path]

    def get_data_or_none(self, path):
        return None

    def call(self, method, path, params=None, body=None):
        self.writes.append((method, path, body))
        return {"data": {"id": "new"}}


class PusherTest(unittest.TestCase):
    def run_push(self, apply, contact=None):
        listing = pl.load_listing()
        asc = FakeAsc(listing["age_rating"].keys())
        pusher = pl.Pusher(asc, "1", apply)
        with tempfile.TemporaryDirectory() as tmp, redirect_stdout(io.StringIO()) as out:
            contact_path = Path(tmp) / "contact.local.json"
            if contact:
                contact_path.write_text(json.dumps(contact))
            pusher.sync_app()
            pusher.sync_app_info(listing)
            version, first_release = pusher.find_version("1.3.0", listing["copyright"])
            pusher.sync_version_text(version["id"], listing, first_release)
            pusher.sync_build(version["id"], "1.3.0")
            pusher.sync_review(version["id"], listing["review_notes"], contact_path=contact_path)
        return asc.writes, out.getvalue()

    def test_dry_run_writes_nothing(self):
        writes, out = self.run_push(apply=False)
        self.assertEqual(writes, [])
        self.assertIn("would set version versionString: '1.3.0'", out)
        self.assertIn("would attach build 10300", out)

    def test_apply_writes_listing_and_skips_whats_new_on_first_release(self):
        writes, _ = self.run_push(apply=True, contact={
            "contactFirstName": "A", "contactLastName": "B", "contactPhone": "+44 1",
            "demoAccountName": "demo", "demoAccountPassword": "secret"})
        by_path = {(method, path): body for method, path, body in writes}

        version_text = by_path[("PATCH", "/v1/appStoreVersionLocalizations/verloc")]["data"]["attributes"]
        self.assertEqual(version_text["supportUrl"], "https://gamedeals.bam.pm/")
        self.assertNotIn("whatsNew", version_text)

        info = by_path[("PATCH", "/v1/appInfos/info")]["data"]["relationships"]
        self.assertEqual(info["primaryCategory"]["data"]["id"], "SHOPPING")
        self.assertEqual(by_path[("PATCH", "/v1/appStoreVersions/ver/relationships/build")]["data"]["id"], "build")

        review = by_path[("POST", "/v1/appStoreReviewDetails")]["data"]["attributes"]
        self.assertTrue(review["demoAccountRequired"])
        self.assertEqual(review["demoAccountPassword"], "secret")

    def test_review_information_waits_for_name_and_phone(self):
        writes, out = self.run_push(apply=True, contact={"contactFirstName": "", "demoAccountName": "demo"})
        self.assertNotIn("/v1/appStoreReviewDetails", [path for _, path, _ in writes])
        self.assertIn("needs contactFirstName, contactLastName, contactPhone", out)

    def test_version_added_for_review_is_still_edited(self):
        asc = FakeAsc([])
        asc.get_all = lambda path, params=None: [{"id": "ver", "attributes": {"appVersionState": "READY_FOR_REVIEW", "versionString": "1.3.0"}}]
        with redirect_stdout(io.StringIO()):
            version, _ = pl.Pusher(asc, "1", apply=True).find_version("1.3.0", "2026 Bam")
        self.assertEqual(version["id"], "ver")
        self.assertNotIn("POST", [method for method, _, _ in asc.writes])

    def test_version_in_review_stops_the_push(self):
        asc = FakeAsc([])
        asc.get_all = lambda path, params=None: [{"id": "ver", "attributes": {"appVersionState": "WAITING_FOR_REVIEW", "versionString": "1.3.0"}}]
        with self.assertRaises(pl.ListingError) as caught, redirect_stdout(io.StringIO()):
            pl.Pusher(asc, "1", apply=True).find_version("1.4.0", "2026 Bam")
        self.assertIn("1.3.0 is WAITING_FOR_REVIEW", str(caught.exception))
        self.assertEqual(asc.writes, [])

    def test_unknown_age_rating_question_fails_with_the_known_ones(self):
        asc = FakeAsc(["violenceRealistic"])
        pusher = pl.Pusher(asc, "1", apply=False)
        with self.assertRaises(pl.ListingError) as caught, redirect_stdout(io.StringIO()):
            pusher.sync_age_rating("info", {"violenceRealistic": "NONE", "madeUpQuestion": False})
        self.assertIn("madeUpQuestion", str(caught.exception))
        self.assertIn("It knows: violenceRealistic", str(caught.exception))


if __name__ == "__main__":
    unittest.main()

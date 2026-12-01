#!/usr/bin/env bash
# Promotes a release that is already on the Play internal track to production, without uploading anything.
#
# Play gets no new binary: the production release names the versionCode internal already holds, so production runs the
# exact bundle that was tested there. (Uploading the AAB again, as google-play-deploy does, is refused by Play as a
# duplicate versionCode.) Uses the Android Publisher API directly: one edit, checked and committed.
#
# Env:
#   SERVICE_ACCOUNT_JSON  path to the Play service account key (JSON)
#   PACKAGE_NAME          e.g. pm.bam.gamedeals
#   VERSION_CODE          the versionCode to promote; must be on the internal track
#   USER_FRACTION         staged rollout share for a new production release, e.g. 0.1
#   WHATSNEW_DIR          optional; files named whatsnew-<locale> become the release notes
#   PLAY_API_BASE         optional; defaults to Google's API (the tests point it at a mock)
#
# Safe to run twice: if production already has this versionCode, nothing changes. That keeps a staged share someone
# raised in the Play Console since.
set -euo pipefail

: "${SERVICE_ACCOUNT_JSON:?path to the Play service account JSON}"
: "${PACKAGE_NAME:?package name}"
: "${VERSION_CODE:?versionCode to promote}"
: "${USER_FRACTION:?staged rollout fraction, e.g. 0.1}"
[[ "$VERSION_CODE" =~ ^[0-9]+$ ]] || { echo "ERROR: VERSION_CODE '$VERSION_CODE' is not a number." >&2; exit 1; }
API="${PLAY_API_BASE:-https://androidpublisher.googleapis.com}/androidpublisher/v3/applications/$PACKAGE_NAME"

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }

# OAuth token for the service account: a signed JWT exchanged at its token_uri.
client_email=$(jq -r '.client_email' "$SERVICE_ACCOUNT_JSON")
token_uri=$(jq -r '.token_uri // "https://oauth2.googleapis.com/token"' "$SERVICE_ACCOUNT_JSON")
jq -r '.private_key' "$SERVICE_ACCOUNT_JSON" > "$work/key.pem"
now=$(date +%s)
header=$(printf '{"alg":"RS256","typ":"JWT"}' | b64url)
claims=$(jq -cn --arg iss "$client_email" --arg aud "$token_uri" --argjson iat "$now" \
  '{iss: $iss, scope: "https://www.googleapis.com/auth/androidpublisher", aud: $aud, iat: $iat, exp: ($iat + 600)}' | b64url)
signature=$(printf '%s.%s' "$header" "$claims" | openssl dgst -sha256 -sign "$work/key.pem" | b64url)
token=$(curl -fsS -X POST "$token_uri" \
  --data-urlencode "grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer" \
  --data-urlencode "assertion=$header.$claims.$signature" | jq -r '.access_token')
[[ -n "$token" && "$token" != "null" ]] || { echo "ERROR: no access token from $token_uri." >&2; exit 1; }
auth=(-H "Authorization: Bearer $token")

edit=$(curl -fsS -X POST "${auth[@]}" "$API/edits" | jq -r '.id')
[[ -n "$edit" && "$edit" != "null" ]] || { echo "ERROR: Play didn't open an edit." >&2; exit 1; }
discard() { curl -fsS -X DELETE "${auth[@]}" "$API/edits/$edit" > /dev/null || true; }

has_code() { jq -e --arg code "$VERSION_CODE" '[.releases[]?.versionCodes[]?] | index($code) != null' > /dev/null; }

if ! curl -fsS "${auth[@]}" "$API/edits/$edit/tracks/internal" | has_code; then
  discard
  echo "ERROR: versionCode $VERSION_CODE isn't on the internal track; only what internal holds can be promoted." >&2
  exit 1
fi

if curl -fsS "${auth[@]}" "$API/edits/$edit/tracks/production" | has_code; then
  discard
  echo "versionCode $VERSION_CODE is already on production; nothing to do."
  exit 0
fi

notes='[]'
if [[ -n "${WHATSNEW_DIR:-}" && -d "$WHATSNEW_DIR" ]]; then
  for file in "$WHATSNEW_DIR"/whatsnew-*; do
    [[ -f "$file" ]] || continue
    notes=$(jq -c --arg lang "${file##*/whatsnew-}" --rawfile text "$file" '. + [{language: $lang, text: ($text | rtrimstr("\n"))}]' <<< "$notes")
  done
fi

body=$(jq -cn --arg code "$VERSION_CODE" --argjson fraction "$USER_FRACTION" --argjson notes "$notes" \
  '{track: "production", releases: [{versionCodes: [$code], status: "inProgress", userFraction: $fraction}
    + (if ($notes | length) > 0 then {releaseNotes: $notes} else {} end)]}')
curl -fsS -X PUT "${auth[@]}" -H "Content-Type: application/json" -d "$body" "$API/edits/$edit/tracks/production" > /dev/null \
  || { discard; echo "ERROR: Play refused the production release." >&2; exit 1; }
curl -fsS -X POST "${auth[@]}" "$API/edits/$edit:commit" > /dev/null \
  || { discard; echo "ERROR: Play refused to commit the edit." >&2; exit 1; }
echo "Promoted versionCode $VERSION_CODE to production at $USER_FRACTION."

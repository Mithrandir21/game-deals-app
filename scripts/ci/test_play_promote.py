"""Tests for play-promote.sh against a mock Play API: run with `python3 scripts/ci/test_play_promote.py`.

Needs bash, curl, jq and openssl, as on the Bitrise Ubuntu stack. Nothing here talks to Google.
"""

import base64
import json
import os
import subprocess
import tempfile
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs

SCRIPT = Path(__file__).with_name("play-promote.sh")
PREFIX = "/androidpublisher/v3/applications/pm.bam.gamedeals"


class MockPlay:
    """The parts of the Android Publisher API the script uses, recording every call."""

    def __init__(self, internal, production):
        self.tracks = {"internal": internal, "production": production}
        self.calls = []
        self.put_body = None
        self.assertion = None
        mock = self

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def _reply(self, status, body):
                data = json.dumps(body).encode()
                self.send_response(status)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

            def _record(self):
                length = int(self.headers.get("Content-Length") or 0)
                body = self.rfile.read(length).decode() if length else ""
                mock.calls.append((self.command, self.path))
                return body

            def do_POST(self):
                body = self._record()
                if self.path == "/token":
                    form = parse_qs(body)
                    assert form["grant_type"] == ["urn:ietf:params:oauth:grant-type:jwt-bearer"]
                    mock.assertion = form["assertion"][0]
                    return self._reply(200, {"access_token": "test-token"})
                if self.headers.get("Authorization") != "Bearer test-token":
                    return self._reply(401, {})
                if self.path == f"{PREFIX}/edits":
                    return self._reply(200, {"id": "edit1"})
                if self.path == f"{PREFIX}/edits/edit1:commit":
                    return self._reply(200, {"id": "edit1"})
                return self._reply(404, {})

            def do_GET(self):
                self._record()
                for name, codes in mock.tracks.items():
                    if self.path == f"{PREFIX}/edits/edit1/tracks/{name}":
                        return self._reply(200, {"track": name, "releases": [{"versionCodes": codes, "status": "completed"}] if codes else []})
                return self._reply(404, {})

            def do_PUT(self):
                mock.put_body = json.loads(self._record())
                return self._reply(200, mock.put_body)

            def do_DELETE(self):
                self._record()
                return self._reply(204 if self.path == f"{PREFIX}/edits/edit1" else 404, {})

        self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.base = f"http://127.0.0.1:{self.server.server_address[1]}"

    def close(self):
        self.server.shutdown()


class PlayPromoteTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        key = Path(self.dir.name, "key.pem")
        subprocess.run(["openssl", "genrsa", "-out", str(key), "2048"], check=True, capture_output=True)
        self.whatsnew = Path(self.dir.name, "whatsnew")
        self.whatsnew.mkdir()
        Path(self.whatsnew, "whatsnew-en-US").write_text("Fixes and a faster Home.\n")

    def tearDown(self):
        self.dir.cleanup()

    def run_script(self, mock, version_code="10603"):
        service = Path(self.dir.name, "service.json")
        service.write_text(json.dumps({
            "client_email": "ci@example.iam.gserviceaccount.com",
            "private_key": Path(self.dir.name, "key.pem").read_text(),
            "token_uri": f"{mock.base}/token",
        }))
        env = dict(os.environ, SERVICE_ACCOUNT_JSON=str(service), PACKAGE_NAME="pm.bam.gamedeals", VERSION_CODE=version_code,
                   USER_FRACTION="0.1", WHATSNEW_DIR=str(self.whatsnew), PLAY_API_BASE=mock.base)
        return subprocess.run(["bash", str(SCRIPT)], env=env, capture_output=True, text=True)

    def test_promotes_the_internal_versioncode_to_production_without_uploading(self):
        mock = MockPlay(internal=["10603"], production=["10602"])
        try:
            result = self.run_script(mock)
        finally:
            mock.close()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(mock.put_body, {"track": "production", "releases": [{
            "versionCodes": ["10603"], "status": "inProgress", "userFraction": 0.1,
            "releaseNotes": [{"language": "en-US", "text": "Fixes and a faster Home."}],
        }]})
        self.assertIn(("POST", f"{PREFIX}/edits/edit1:commit"), mock.calls)
        self.assertFalse([c for c in mock.calls if "upload" in c[1] or "bundles" in c[1]], "nothing is uploaded")
        self.assert_signed_by_service_account(mock.assertion, f"{mock.base}/token")

    def assert_signed_by_service_account(self, jwt, audience):
        unpad = lambda part: base64.urlsafe_b64decode(part + "=" * (-len(part) % 4))
        header, claims, signature = jwt.split(".")
        self.assertEqual(json.loads(unpad(header)), {"alg": "RS256", "typ": "JWT"})
        body = json.loads(unpad(claims))
        self.assertEqual(body["iss"], "ci@example.iam.gserviceaccount.com")
        self.assertEqual(body["aud"], audience)
        self.assertEqual(body["scope"], "https://www.googleapis.com/auth/androidpublisher")
        key, public, signed, sig = (Path(self.dir.name, n) for n in ("key.pem", "pub.pem", "signed", "sig"))
        subprocess.run(["openssl", "rsa", "-in", str(key), "-pubout", "-out", str(public)], check=True, capture_output=True)
        signed.write_text(f"{header}.{claims}")
        sig.write_bytes(unpad(signature))
        verify = subprocess.run(["openssl", "dgst", "-sha256", "-verify", str(public), "-signature", str(sig), str(signed)],
                                capture_output=True, text=True)
        self.assertEqual(verify.returncode, 0, verify.stdout + verify.stderr)

    def test_refuses_a_versioncode_that_isnt_on_internal(self):
        mock = MockPlay(internal=["10602"], production=["10602"])
        try:
            result = self.run_script(mock)
        finally:
            mock.close()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("isn't on the internal track", result.stderr)
        self.assertIsNone(mock.put_body)
        self.assertIn(("DELETE", f"{PREFIX}/edits/edit1"), mock.calls)
        self.assertNotIn(("POST", f"{PREFIX}/edits/edit1:commit"), mock.calls)

    def test_running_it_again_changes_nothing(self):
        # Already promoted (and perhaps raised past 10% in the Play Console since): left alone.
        mock = MockPlay(internal=["10603"], production=["10603"])
        try:
            result = self.run_script(mock)
        finally:
            mock.close()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("already on production", result.stdout)
        self.assertIsNone(mock.put_body)
        self.assertNotIn(("POST", f"{PREFIX}/edits/edit1:commit"), mock.calls)

    def test_a_non_numeric_versioncode_stops_before_any_call(self):
        mock = MockPlay(internal=["10603"], production=[])
        try:
            result = self.run_script(mock, version_code="1.6.3")
        finally:
            mock.close()
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(mock.calls, [])


if __name__ == "__main__":
    unittest.main()

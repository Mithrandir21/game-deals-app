#!/usr/bin/env python3
"""Read the current GameDeals TestFlight beta review state without printing credentials."""

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "store" / "ios"))

from push_listing import Asc  # noqa: E402


def main():
    config = json.loads(Path(__file__).with_name("asc.local.json").read_text())
    private_key = Path(config["key_path"]).read_text()
    asc = Asc(config["key_id"], config["issuer_id"], private_key)

    build_id = config["build_id"]
    version = asc.get(f"/v1/builds/{build_id}/preReleaseVersion")["data"]["attributes"]["version"]
    if version != "1.6.0":
        raise SystemExit(f"Unexpected TestFlight version: {version}")

    review = asc.get(f"/v1/builds/{build_id}/betaAppReviewSubmission")["data"]
    detail = asc.get(f"/v1/builds/{build_id}/buildBetaDetail")["data"]["attributes"]
    print(json.dumps({
        "version": version,
        "beta_review_state": review["attributes"]["betaReviewState"] if review else None,
        "external_build_state": detail["externalBuildState"],
    }))


if __name__ == "__main__":
    main()

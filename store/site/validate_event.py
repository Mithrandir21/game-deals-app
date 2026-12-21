import json
import re
from datetime import datetime, timedelta
from pathlib import Path


EVENT_PATH = Path(__file__).with_name("winter-sale-2026.json")
TEST_EVENT_PATH = Path(__file__).with_name("winter-sale-2026-test.json")
EVENT_IDS = {EVENT_PATH.name: "steam-winter-2026", TEST_EVENT_PATH.name: "steam-winter-2026-test"}
# The current-sale file (schema 2) and its test twin, read by every app from the reusable guide on.
SALE_PATH = Path(__file__).with_name("sale.json")
SALE_TEST_PATH = Path(__file__).with_name("sale-test.json")
# The looks the apps in the repository know. An app meeting a look it doesn't know shows a plain one, so this only
# catches typos; add a look here in the same release that adds it to the app.
KNOWN_LOOKS = {"winter", "spring", "neutral"}
EVENT_ID = re.compile(r"[a-z0-9]+(-[a-z0-9]+)*")
MAX_NAME_CHARS = 40


def unique_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate key: {key}")
        result[key] = value
    return result


# The one form every reader takes: the iOS app's default ISO 8601 parser rejects fractions of a second and a missing
# seconds field, both of which Python would accept.
WHOLE_SECOND_UTC = re.compile(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z")


def utc_instant(value, name):
    if not isinstance(value, str) or not value.endswith("Z"):
        raise ValueError(f"{name} must be a UTC instant ending in Z")
    if not WHOLE_SECOND_UTC.fullmatch(value):
        raise ValueError(f"{name} must be written like 2026-12-18T17:00:00Z, to the whole second")
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError as error:
        raise ValueError(f"Invalid {name}") from error
    if parsed.utcoffset() != timedelta(0):
        raise ValueError(f"{name} must be UTC")
    return parsed


def validate_document(text, event_id="steam-winter-2026"):
    """The 2026 Winter Sale's own file (schema 1), read by apps before the current-sale file."""
    document = json.loads(text, object_pairs_hook=unique_keys)
    if not isinstance(document, dict):
        raise ValueError("Event document must be an object")
    if type(document.get("schemaVersion")) is not int or document["schemaVersion"] != 1:
        raise ValueError("Unsupported schema version")
    if document.get("eventId") != event_id:
        raise ValueError("Unexpected event ID")
    return validate_common(document)


def validate_sale_document(text, test=False):
    """The current-sale file (schema 2). A test file's event ID ends in "-test" and a real one's never does, as the app
    requires, so a test reminder can't use up a real sale's one reminder."""
    document = json.loads(text, object_pairs_hook=unique_keys)
    if not isinstance(document, dict):
        raise ValueError("Event document must be an object")
    if type(document.get("schemaVersion")) is not int or document["schemaVersion"] != 2:
        raise ValueError("Unsupported schema version")
    event_id = document.get("eventId")
    if not isinstance(event_id, str) or not EVENT_ID.fullmatch(event_id):
        raise ValueError("eventId must be lowercase words joined by hyphens, like steam-spring-2027")
    if event_id.endswith("-test") != test:
        raise ValueError("A test file's eventId must end in -test, and only a test file's")
    name = document.get("name")
    if not isinstance(name, str) or not name.strip() or len(name) > MAX_NAME_CHARS:
        raise ValueError(f"name must be the sale's name, 1 to {MAX_NAME_CHARS} characters, like Spring Sale")
    if name.lower().startswith("the "):
        raise ValueError('name is read after "The" ("The Spring Sale is on"), so it must not start with it')
    if document.get("look") not in KNOWN_LOOKS:
        raise ValueError(f"look must be one of {sorted(KNOWN_LOOKS)}")
    return validate_common(document)


def validate_common(document):
    if type(document.get("enabled")) is not bool:
        raise ValueError("enabled must be a boolean")
    visible_from = utc_instant(document.get("visibleFrom"), "visibleFrom")
    sale_start = utc_instant(document.get("saleStart"), "saleStart")
    end = utc_instant(document.get("end"), "end")
    if not visible_from < sale_start < end:
        raise ValueError("Expected visibleFrom < saleStart < end")
    copy = document.get("copy")
    if not isinstance(copy, dict) or any(not isinstance(copy.get(key), str) or not copy[key].strip() for key in ("title", "beforeSale", "duringSale")):
        raise ValueError("Event copy is incomplete")
    return document


if __name__ == "__main__":
    import sys

    paths = [Path(arg) for arg in sys.argv[1:]] or [EVENT_PATH, TEST_EVENT_PATH, SALE_PATH, SALE_TEST_PATH]
    for path in paths:
        if path.name in EVENT_IDS:
            validated = validate_document(path.read_text(), EVENT_IDS[path.name])
        else:
            validated = validate_sale_document(path.read_text(), test=path.name.endswith("-test.json"))
        print(f"Valid event document: {validated['eventId']}, enabled={validated['enabled']}")

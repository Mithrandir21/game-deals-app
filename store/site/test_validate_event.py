import json
import unittest
from pathlib import Path

from validate_event import validate_document, validate_sale_document


VALID = json.loads(Path(__file__).with_name("winter-sale-2026.json").read_text())


class EventDocumentValidationTest(unittest.TestCase):
    def test_checked_in_document_is_valid(self):
        self.assertEqual("steam-winter-2026", validate_document(json.dumps(VALID))["eventId"])

    def test_checked_in_test_document_is_valid_and_off(self):
        text = Path(__file__).with_name("winter-sale-2026-test.json").read_text()
        document = validate_document(text, "steam-winter-2026-test")
        self.assertFalse(document["enabled"])

    def test_a_test_document_is_not_a_real_one(self):
        text = Path(__file__).with_name("winter-sale-2026-test.json").read_text()
        with self.assertRaisesRegex(ValueError, "Unexpected event ID"):
            validate_document(text)

    def test_duplicate_keys_are_rejected(self):
        with self.assertRaisesRegex(ValueError, "Duplicate key"):
            validate_document('{"enabled":true,"enabled":false}')

    def test_invalid_time_order_is_rejected(self):
        invalid = dict(VALID, saleStart=VALID["visibleFrom"])
        with self.assertRaisesRegex(ValueError, "visibleFrom < saleStart < end"):
            validate_document(json.dumps(invalid))

    def test_fractional_seconds_or_missing_seconds_are_rejected(self):
        for value in ("2026-12-18T17:00:00.000Z", "2026-12-18T17:00Z"):
            with self.subTest(value=value), self.assertRaisesRegex(ValueError, "whole second"):
                validate_document(json.dumps(dict(VALID, saleStart=value)))

    def test_unknown_fields_are_allowed(self):
        older = dict(VALID, handPicks=["ignored"])
        self.assertIn("handPicks", validate_document(json.dumps(older)))



SALE = json.loads(Path(__file__).with_name("sale.json").read_text())


class SaleDocumentValidationTest(unittest.TestCase):
    """The current-sale file (schema 2) that every app from the reusable guide on reads."""

    def test_checked_in_sale_document_is_valid_and_off(self):
        document = validate_sale_document(json.dumps(SALE))
        self.assertEqual("steam-spring-2027", document["eventId"])
        self.assertFalse(document["enabled"])

    def test_checked_in_sale_test_document_is_valid_and_off(self):
        text = Path(__file__).with_name("sale-test.json").read_text()
        self.assertFalse(validate_sale_document(text, test=True)["enabled"])

    def test_test_and_real_ids_stay_apart(self):
        # A real id in the test file, or a test id in the real one, would let a test reminder use up a real one.
        with self.assertRaisesRegex(ValueError, "must end in -test"):
            validate_sale_document(json.dumps(SALE), test=True)
        with self.assertRaisesRegex(ValueError, "must end in -test"):
            validate_sale_document(json.dumps(dict(SALE, eventId="steam-spring-2027-test")))

    def test_the_winter_schema_is_not_a_sale_document(self):
        with self.assertRaisesRegex(ValueError, "Unsupported schema version"):
            validate_sale_document(json.dumps(VALID))

    def test_a_badly_formed_event_id_is_rejected(self):
        for value in ("Steam Spring 2027", "steam_spring", "-spring", ""):
            with self.subTest(value=value), self.assertRaisesRegex(ValueError, "eventId"):
                validate_sale_document(json.dumps(dict(SALE, eventId=value)))

    def test_the_name_must_read_after_the(self):
        for value in ("", "   ", "The Spring Sale", "x" * 41):
            with self.subTest(value=value), self.assertRaisesRegex(ValueError, "name"):
                validate_sale_document(json.dumps(dict(SALE, name=value)))
        without = {key: value for key, value in SALE.items() if key != "name"}
        with self.assertRaisesRegex(ValueError, "name"):
            validate_sale_document(json.dumps(without))

    def test_only_known_looks_pass(self):
        for value in ("winter", "spring", "neutral"):
            self.assertEqual(value, validate_sale_document(json.dumps(dict(SALE, look=value)))["look"])
        for value in ("Spring", "summer", None):
            with self.subTest(value=value), self.assertRaisesRegex(ValueError, "look"):
                validate_sale_document(json.dumps(dict(SALE, look=value)))

    def test_the_shared_rules_still_apply(self):
        with self.assertRaisesRegex(ValueError, "visibleFrom < saleStart < end"):
            validate_sale_document(json.dumps(dict(SALE, saleStart=SALE["end"])))
        with self.assertRaisesRegex(ValueError, "copy"):
            validate_sale_document(json.dumps(dict(SALE, copy=dict(SALE["copy"], title=" "))))


if __name__ == "__main__":
    unittest.main()

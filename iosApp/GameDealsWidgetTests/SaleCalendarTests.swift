import XCTest

final class SaleCalendarTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)

    func test_a_running_big_sale_counts_down_to_its_end_and_the_soonest_ending_one_wins() {
        let later = sale("later", startsIn: -days(2), lasts: days(10))
        let sooner = sale("sooner", startsIn: -days(1), lasts: days(3))
        let fest = sale("fest", startsIn: -days(1), lasts: days(1), kind: .fest)

        let countdown = SaleCalendar.countdown([later, fest, sooner], at: now)

        XCTAssertEqual(countdown, .running(sooner))
        XCTAssertEqual(countdown?.target, sooner.end)
    }

    func test_a_big_sale_starting_within_a_week_takes_over_from_a_running_fest() {
        let fest = sale("fest", startsIn: -days(1), lasts: days(4), kind: .fest)
        let big = sale("big", startsIn: days(6), lasts: days(14))

        let countdown = SaleCalendar.countdown([fest, big], at: now)

        XCTAssertEqual(countdown, .upcoming(big))
        XCTAssertEqual(countdown?.target, big.start)
    }

    func test_a_running_fest_shows_when_no_big_sale_is_within_a_week() {
        let fest = sale("fest", startsIn: -days(1), lasts: days(4), kind: .fest)
        let big = sale("big", startsIn: days(8), lasts: days(14))

        XCTAssertEqual(SaleCalendar.countdown([fest, big], at: now), .running(fest))
    }

    func test_with_nothing_running_the_next_sale_to_start_is_upcoming() {
        let first = sale("first", startsIn: days(10), lasts: days(3), kind: .fest)
        let second = sale("second", startsIn: days(20), lasts: days(3))
        let over = sale("over", startsIn: -days(9), lasts: days(3))

        XCTAssertEqual(SaleCalendar.countdown([second, over, first], at: now), .upcoming(first))
    }

    func test_there_is_no_countdown_when_every_sale_is_over() {
        let over = sale("over", startsIn: -days(9), lasts: days(3))
        let endsNow = sale("ends-now", startsIn: -days(2), lasts: days(2))

        XCTAssertNil(SaleCalendar.countdown([over, endsNow], at: now))
        XCTAssertNil(SaleCalendar.countdown([], at: now))
    }

    func test_a_big_sale_ending_within_eight_hours_gets_a_lock_screen_countdown() {
        let big = sale("big", startsIn: -days(3), lasts: days(3) + hours(7))

        XCTAssertEqual(SaleCalendar.liveActivitySale([big], at: now), big)
    }

    func test_a_big_sale_ending_in_exactly_eight_hours_gets_a_lock_screen_countdown() {
        let big = sale("big", startsIn: -days(3), lasts: days(3) + hours(8))

        XCTAssertEqual(SaleCalendar.liveActivitySale([big], at: now), big)
    }

    func test_a_big_sale_ending_a_second_after_eight_hours_gets_no_lock_screen_countdown_yet() {
        let big = sale("big", startsIn: -days(3), lasts: days(3) + hours(8) + 1)

        XCTAssertNil(SaleCalendar.liveActivitySale([big], at: now))
    }

    func test_a_fest_ending_soon_gets_no_lock_screen_countdown() {
        let fest = sale("fest", startsIn: -days(3), lasts: days(3) + hours(1), kind: .fest)

        XCTAssertNil(SaleCalendar.liveActivitySale([fest], at: now))
    }

    func test_with_nothing_running_there_is_no_lock_screen_countdown_even_for_a_short_sale_about_to_start() {
        let soon = sale("soon", startsIn: hours(1), lasts: hours(2))
        let over = sale("over", startsIn: -days(2), lasts: days(2) - hours(1))

        XCTAssertNil(SaleCalendar.liveActivitySale([soon, over], at: now))
    }

    func test_a_running_fest_gets_no_lock_screen_countdown_when_a_big_sale_starts_within_a_week() {
        let fest = sale("fest", startsIn: -days(3), lasts: days(3) + hours(1), kind: .fest)
        let big = sale("big", startsIn: hours(2), lasts: hours(3))

        XCTAssertEqual(SaleCalendar.countdown([fest, big], at: now), .upcoming(big))
        XCTAssertNil(SaleCalendar.liveActivitySale([fest, big], at: now))
    }

    func test_of_two_big_sales_ending_soon_the_lock_screen_counts_down_the_one_ending_first() {
        let later = sale("later", startsIn: -days(3), lasts: days(3) + hours(5))
        let sooner = sale("sooner", startsIn: -days(1), lasts: days(1) + hours(2))

        XCTAssertEqual(SaleCalendar.liveActivitySale([later, sooner], at: now), sooner)
    }

    func test_a_well_formed_sales_file_reads_its_dates_and_kinds() throws {
        let sales = try XCTUnwrap(SaleCalendar.decode(Data(
            #"""
            {"schemaVersion": 1, "sales": [
              {"id": "steam-winter", "store": "Steam", "name": "Steam Winter Sale", "kind": "big", "start": "2026-12-17T18:00:00Z", "end": "2027-01-04T18:00:00Z"},
              {"id": "rhythm", "store": "Steam", "name": "Rhythm Fest", "kind": "fest", "start": "2027-03-08T18:00:00Z", "end": "2027-03-15T17:00:00Z"}
            ]}
            """#.utf8
        )))

        XCTAssertEqual(sales, [
            StoreSale(id: "steam-winter", store: "Steam", name: "Steam Winter Sale", start: date("2026-12-17T18:00:00Z"), end: date("2027-01-04T18:00:00Z"), kind: .big),
            StoreSale(id: "rhythm", store: "Steam", name: "Rhythm Fest", start: date("2027-03-08T18:00:00Z"), end: date("2027-03-15T17:00:00Z"), kind: .fest),
        ])
    }

    func test_a_sale_with_no_kind_or_an_unknown_kind_counts_as_big() throws {
        let sales = try XCTUnwrap(SaleCalendar.decode(Data(
            #"""
            {"schemaVersion": 1, "sales": [
              {"id": "none", "store": "GOG", "name": "No Kind", "start": "2027-01-01T00:00:00Z", "end": "2027-01-02T00:00:00Z"},
              {"id": "mega", "store": "GOG", "name": "Mega", "kind": "mega", "start": "2027-01-01T00:00:00Z", "end": "2027-01-02T00:00:00Z"}
            ]}
            """#.utf8
        )))

        XCTAssertEqual(sales.map(\.kind), [.big, .big])
    }

    func test_a_malformed_sales_file_cannot_be_read() {
        XCTAssertNil(SaleCalendar.decode(Data("not json".utf8)))
        XCTAssertNil(SaleCalendar.decode(Data(#"{"schemaVersion": 1, "sales": "soon"}"#.utf8)))
    }

    func test_a_sales_file_of_another_schema_cannot_be_read() {
        XCTAssertNil(SaleCalendar.decode(Data(#"{"schemaVersion": 2, "sales": []}"#.utf8)))
    }

    func test_a_sale_with_a_bad_date_reversed_dates_or_a_blank_name_is_skipped_and_the_rest_are_kept() throws {
        let sales = try XCTUnwrap(SaleCalendar.decode(Data(
            #"""
            {"schemaVersion": 1, "sales": [
              {"id": "bad-date", "store": "Steam", "name": "Bad Date", "start": "17 December", "end": "2027-01-04T18:00:00Z"},
              {"id": "reversed", "store": "Steam", "name": "Reversed", "start": "2027-01-04T18:00:00Z", "end": "2026-12-17T18:00:00Z"},
              {"id": "blank", "store": "Steam", "name": "  ", "start": "2026-12-17T18:00:00Z", "end": "2027-01-04T18:00:00Z"},
              {"id": "good", "store": "Steam", "name": "Good", "start": "2026-12-17T18:00:00Z", "end": "2027-01-04T18:00:00Z"}
            ]}
            """#.utf8
        )))

        XCTAssertEqual(sales.map(\.id), ["good"])
    }

    func test_a_sale_missing_a_field_makes_the_whole_file_unreadable() {
        let file = #"""
            {"schemaVersion": 1, "sales": [
              {"id": "no-end", "store": "Steam", "name": "No End", "start": "2026-12-17T18:00:00Z"},
              {"id": "good", "store": "Steam", "name": "Good", "start": "2026-12-17T18:00:00Z", "end": "2027-01-04T18:00:00Z"}
            ]}
            """#

        XCTAssertNil(SaleCalendar.decode(Data(file.utf8)))
    }

    private func sale(_ id: String, startsIn offset: TimeInterval, lasts duration: TimeInterval, kind: SaleKind = .big) -> StoreSale {
        let start = now.addingTimeInterval(offset)
        return StoreSale(id: id, store: "Steam", name: id, start: start, end: start.addingTimeInterval(duration), kind: kind)
    }

    private func days(_ count: Double) -> TimeInterval { count * 24 * 60 * 60 }

    private func hours(_ count: Double) -> TimeInterval { count * 60 * 60 }

    private func date(_ iso: String) -> Date { ISO8601DateFormatter().date(from: iso)! }
}

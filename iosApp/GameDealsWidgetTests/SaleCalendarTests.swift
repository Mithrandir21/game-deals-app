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

    private func sale(_ id: String, startsIn offset: TimeInterval, lasts duration: TimeInterval, kind: SaleKind = .big) -> StoreSale {
        let start = now.addingTimeInterval(offset)
        return StoreSale(id: id, store: "Steam", name: id, start: start, end: start.addingTimeInterval(duration), kind: kind)
    }

    private func days(_ count: Double) -> TimeInterval { count * 24 * 60 * 60 }
}

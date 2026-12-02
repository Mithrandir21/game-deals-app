import XCTest

final class GamerPowerTests: XCTestCase {
    private let giveawaysURL = "https://www.gamerpower.com/api/giveaways?platform=pc&type=game&sort-by=date"
    private let twoGiveaways = Data(
        #"""
        [
          {"id": 1, "title": "Hades (Epic Games) Giveaway", "worth": "N/A", "thumbnail": null, "end_date": "2026-12-09 23:59:00"},
          {"id": 2, "title": "Tunic", "worth": "$29.99", "thumbnail": null, "end_date": "N/A"}
        ]
        """#.utf8
    )

    override func setUp() {
        StubURLProtocol.install()
    }

    override func tearDown() {
        StubURLProtocol.reset()
    }

    func test_a_201_with_an_empty_body_means_nothing_is_free() async {
        StubURLProtocol.stub(giveawaysURL, status: 201)

        let games = await GamerPower.freeGames(limit: 7)

        XCTAssertEqual(games?.count, 0)
        XCTAssertEqual(StubURLProtocol.requestedURLs, [giveawaysURL])
    }

    func test_any_other_status_is_a_failure_even_with_a_readable_body() async {
        StubURLProtocol.stub(giveawaysURL, status: 500, body: twoGiveaways)

        let games = await GamerPower.freeGames(limit: 7)

        XCTAssertNil(games)
    }

    func test_the_giveaway_suffix_is_dropped_from_titles() async throws {
        StubURLProtocol.stub(giveawaysURL, body: twoGiveaways)

        let fetched = await GamerPower.freeGames(limit: 7)
        let games = try XCTUnwrap(fetched)

        XCTAssertEqual(games.map(\.title), ["Hades (Epic Games)", "Tunic"])
    }

    func test_a_worth_of_n_a_means_no_usual_price() async throws {
        StubURLProtocol.stub(giveawaysURL, body: twoGiveaways)

        let fetched = await GamerPower.freeGames(limit: 7)
        let games = try XCTUnwrap(fetched)

        XCTAssertEqual(games.map(\.worth), [nil, "$29.99"])
    }

    func test_end_dates_are_read_as_utc_and_n_a_means_no_end() async throws {
        StubURLProtocol.stub(giveawaysURL, body: twoGiveaways)

        let fetched = await GamerPower.freeGames(limit: 7)
        let games = try XCTUnwrap(fetched)

        XCTAssertEqual(games.first?.ends, ISO8601DateFormatter().date(from: "2026-12-09T23:59:00Z"))
        XCTAssertNil(games.last?.ends)
    }

    func test_only_as_many_games_as_the_widget_has_rows_are_returned() async throws {
        StubURLProtocol.stub(giveawaysURL, body: twoGiveaways)

        let fetched = await GamerPower.freeGames(limit: 1)
        let games = try XCTUnwrap(fetched)

        XCTAssertEqual(games.map(\.id), [1])
    }
}

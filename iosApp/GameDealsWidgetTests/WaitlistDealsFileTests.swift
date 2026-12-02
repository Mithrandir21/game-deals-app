import XCTest

// The JSON below is the exact text the app writes (domain/src/commonTest/.../widget/WaitlistWidgetFileTest.kt pins the same strings).
final class WaitlistDealsFileTests: XCTestCase {
    private var file: URL!

    override func setUpWithError() throws {
        StubURLProtocol.install()
        let container = try XCTUnwrap(FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: WaitlistDealsFile.appGroup))
        try FileManager.default.createDirectory(at: container, withIntermediateDirectories: true)
        file = container.appendingPathComponent(WaitlistDealsFile.fileName)
        try? FileManager.default.removeItem(at: file)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(at: file)
        StubURLProtocol.reset()
    }

    func test_a_signed_out_file_reads_as_signed_out() async throws {
        try write(#"{"signedIn":false,"loaded":false,"waitlistCount":0,"deals":[],"refreshedAtEpochMs":0}"#)

        guard case .signedOut = await WaitlistDealsFile.read(limit: 7) else { return XCTFail("expected signedOut") }
    }

    func test_signed_in_before_the_waitlist_loads_reads_as_not_loaded() async throws {
        try write(#"{"signedIn":true,"loaded":false,"waitlistCount":2,"deals":[],"refreshedAtEpochMs":0}"#)

        guard case .notLoaded = await WaitlistDealsFile.read(limit: 7) else { return XCTFail("expected notLoaded") }
    }

    func test_an_empty_waitlist_reads_as_empty() async throws {
        try write(#"{"signedIn":true,"loaded":true,"waitlistCount":0,"deals":[],"refreshedAtEpochMs":7}"#)

        guard case .emptyWaitlist = await WaitlistDealsFile.read(limit: 7) else { return XCTFail("expected emptyWaitlist") }
    }

    func test_a_waitlist_with_nothing_on_sale_reads_as_loaded_with_no_deals() async throws {
        try write(#"{"signedIn":true,"loaded":true,"waitlistCount":1,"deals":[],"refreshedAtEpochMs":7}"#)

        guard case .loaded(let deals) = await WaitlistDealsFile.read(limit: 7) else { return XCTFail("expected loaded") }
        XCTAssertTrue(deals.isEmpty)
    }

    func test_a_discounted_game_reads_with_its_prices_and_thumbnail() async throws {
        StubURLProtocol.stub("https://cdn.example/hades.jpg", body: pngData(width: 40))
        try write(
            #"{"signedIn":true,"loaded":true,"waitlistCount":2,"deals":[{"gameId":"hades","title":"Hades","price":"£4.99","regular":"£19.99","#
                + #""discountPercent":75,"shop":"Steam","atHistoricalLow":true,"thumbnailUrl":"https://cdn.example/hades.jpg"}],"refreshedAtEpochMs":1764600000000}"#
        )

        guard case .loaded(let deals) = await WaitlistDealsFile.read(limit: 7) else { return XCTFail("expected loaded") }
        let hades = try XCTUnwrap(deals.first)
        XCTAssertEqual(deals.count, 1)
        XCTAssertEqual(hades.id, "hades")
        XCTAssertEqual(hades.deal.title, "Hades")
        XCTAssertEqual(hades.deal.price, "£4.99")
        XCTAssertEqual(hades.deal.regular, "£19.99")
        XCTAssertEqual(hades.deal.discountPercent, 75)
        XCTAssertEqual(hades.deal.shop, "Steam")
        XCTAssertTrue(hades.deal.atHistoricalLow)
        XCTAssertEqual(hades.thumbnail?.size.width, 40)
    }

    func test_only_as_many_deals_as_the_widget_has_rows_are_read() async throws {
        try write(
            #"{"signedIn":true,"loaded":true,"waitlistCount":2,"deals":["#
                + #"{"gameId":"a","title":"A","price":"£1.00","regular":null,"discountPercent":90,"shop":null,"atHistoricalLow":false,"thumbnailUrl":null},"#
                + #"{"gameId":"b","title":"B","price":"£2.00","regular":null,"discountPercent":50,"shop":null,"atHistoricalLow":false,"thumbnailUrl":null}"#
                + #"],"refreshedAtEpochMs":7}"#
        )

        guard case .loaded(let deals) = await WaitlistDealsFile.read(limit: 1) else { return XCTFail("expected loaded") }
        XCTAssertEqual(deals.map(\.id), ["a"])
        XCTAssertNil(deals.first?.deal.regular)
    }

    func test_a_malformed_file_reads_as_signed_out() async throws {
        try write(#"{"signedIn":true,"loaded":"#)

        guard case .signedOut = await WaitlistDealsFile.read(limit: 7) else { return XCTFail("expected signedOut") }
    }

    func test_a_missing_file_reads_as_signed_out() async {
        guard case .signedOut = await WaitlistDealsFile.read(limit: 7) else { return XCTFail("expected signedOut") }
    }

    private func write(_ json: String) throws {
        try Data(json.utf8).write(to: file)
    }
}

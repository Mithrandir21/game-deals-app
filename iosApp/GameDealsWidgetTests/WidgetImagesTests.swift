import XCTest

final class WidgetImagesTests: XCTestCase {
    override func setUp() {
        StubURLProtocol.install()
    }

    override func tearDown() {
        StubURLProtocol.reset()
    }

    func test_thumbnails_come_back_in_the_order_asked_for_whatever_order_they_arrive_in() async {
        StubURLProtocol.stub("https://img.example/slow", body: pngData(width: 10), delay: 0.6)
        StubURLProtocol.stub("https://img.example/medium", body: pngData(width: 20), delay: 0.3)
        StubURLProtocol.stub("https://img.example/fast", body: pngData(width: 30))
        StubURLProtocol.stub("https://img.example/queued", body: pngData(width: 40))

        let images = await WidgetImages.thumbnails(["https://img.example/slow", nil, "https://img.example/medium", "https://img.example/fast", "https://img.example/queued"])

        XCTAssertEqual(images.map { $0?.size.width }, [10, nil, 20, 30, 40])
    }

    func test_a_stalled_thumbnail_is_cut_off_by_the_budget_and_the_others_still_load() async {
        StubURLProtocol.stub("https://img.example/first", body: pngData(width: 10))
        StubURLProtocol.stall("https://img.example/stalled")
        StubURLProtocol.stub("https://img.example/last", body: pngData(width: 30))
        let started = Date()

        let images = await WidgetImages.thumbnails(["https://img.example/first", "https://img.example/stalled", "https://img.example/last"])

        XCTAssertEqual(images.map { $0?.size.width }, [10, nil, 30])
        XCTAssertLessThan(Date().timeIntervalSince(started), 5)
    }
}

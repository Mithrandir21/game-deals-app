import Foundation
import ObjectiveC
import UIKit

/// Answers every request the widget code makes, so no test reaches the network. A URL with no stub fails as unsupported.
/// `WidgetNetwork.session` is its own URLSession, which a registered URLProtocol doesn't reach, so `install()` makes every new
/// default configuration route through this class; call it before the first test touches `WidgetNetwork`.
final class StubURLProtocol: URLProtocol {
    enum Reply {
        case respond(status: Int, body: Data, delay: TimeInterval)
        case stall
    }

    private static let lock = NSLock()
    private static var replies: [String: Reply] = [:]
    private static var requested: [String] = []

    static func install() {
        _ = routeDefaultConfigurations
        reset()
    }

    static func reset() {
        lock.withLock {
            replies = [:]
            requested = []
        }
    }

    static func stub(_ url: String, status: Int = 200, body: Data = Data(), delay: TimeInterval = 0) {
        lock.withLock { replies[url] = .respond(status: status, body: body, delay: delay) }
    }

    static func stall(_ url: String) {
        lock.withLock { replies[url] = .stall }
    }

    static var requestedURLs: [String] { lock.withLock { requested } }

    private static let routeDefaultConfigurations: Void = {
        let stubbed: @convention(block) (AnyObject) -> URLSessionConfiguration = { _ in
            let configuration = URLSessionConfiguration.ephemeral
            configuration.protocolClasses = [StubURLProtocol.self]
            return configuration
        }
        let original = class_getClassMethod(URLSessionConfiguration.self, #selector(getter: URLSessionConfiguration.default))!
        method_setImplementation(original, imp_implementationWithBlock(stubbed))
    }()

    override class func canInit(with request: URLRequest) -> Bool { true }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let url = request.url?.absoluteString ?? ""
        let reply = Self.lock.withLock {
            Self.requested.append(url)
            return Self.replies[url]
        }
        switch reply {
        case nil:
            client?.urlProtocol(self, didFailWithError: URLError(.unsupportedURL))
        case .stall:
            break
        case .respond(let status, let body, let delay):
            DispatchQueue.global().asyncAfter(deadline: .now() + delay) { [weak self] in
                guard let self, let requestURL = self.request.url else { return }
                let response = HTTPURLResponse(url: requestURL, statusCode: status, httpVersion: "HTTP/1.1", headerFields: nil)!
                self.client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
                self.client?.urlProtocol(self, didLoad: body)
                self.client?.urlProtocolDidFinishLoading(self)
            }
        }
    }

    override func stopLoading() {}
}

/// A plain PNG `width` points wide, so a test can tell images apart by size.
func pngData(width: Int) -> Data {
    let format = UIGraphicsImageRendererFormat()
    format.scale = 1
    return UIGraphicsImageRenderer(size: CGSize(width: width, height: 10), format: format).pngData { context in
        UIColor.red.setFill()
        context.fill(CGRect(x: 0, y: 0, width: width, height: 10))
    }
}

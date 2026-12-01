import Foundation
import WidgetKit
#if canImport(ActivityKit)
import ActivityKit
#endif

/// Starts a lock-screen countdown when a big sale (not a fest) has under eight hours left and the app comes to the foreground, and
/// ends countdowns whose sale is over. Apple caps a Live Activity at about eight hours and only the app can start one,
/// so this covers a sale's last day, not the whole sale. No push: the countdown runs on the phone's clock.
/// With the remote `sale_countdown` switch off, none starts and running ones end; a flip also redraws the widget.
/// Only the latest refresh may act: each one cancels the previous, so an older refresh that read the switch as on can't start a
/// countdown after a newer one turned it off.
@MainActor
enum SaleLiveActivity {
    /// Apple ends a Live Activity after eight hours, so start only within that window.
    static let window: TimeInterval = 8 * 60 * 60

    private static var refreshTask: Task<Void, Never>?
    private static var generation = 0

    static func refresh() {
        #if canImport(ActivityKit)
        guard #available(iOS 16.2, *) else { return }
        refreshTask?.cancel()
        generation += 1
        let refreshGeneration = generation
        refreshTask = Task { await run(generation: refreshGeneration) }
        #endif
    }

    #if canImport(ActivityKit)
    @available(iOS 16.2, *)
    private static func run(generation refreshGeneration: Int) async {
        // Checked after every await: a newer refresh, or the switch turning off, ends this one.
        func stillCurrent() -> Bool { !Task.isCancelled && refreshGeneration == generation }

        let now = Date()
        let wasOn = SaleCountdownSwitch.saved
        let on = await SaleCountdownSwitch.isOn()
        guard stillCurrent() else { return }
        // The widget reads the switch itself, but only every few hours; tell it now.
        if on != wasOn { WidgetCenter.shared.reloadTimelines(ofKind: "SaleCountdownWidget") }
        for activity in Activity<SaleCountdownAttributes>.activities where !on || activity.content.state.endsAt <= now {
            await activity.end(nil, dismissalPolicy: .immediate)
        }
        guard on, stillCurrent(), ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        guard let sales = await SaleCalendar.load(), stillCurrent(), SaleCountdownSwitch.saved,
              case .running(let sale)? = SaleCalendar.countdown(sales, at: now),
              sale.kind == .big,
              sale.end.timeIntervalSince(now) <= window,
              !Activity<SaleCountdownAttributes>.activities.contains(where: { $0.attributes.saleId == sale.id })
        else { return }
        // The loads above can take a while; don't start a countdown for a sale that ended meanwhile.
        guard Date() < sale.end else { return }
        let attributes = SaleCountdownAttributes(saleId: sale.id, saleName: sale.name, store: sale.store)
        let content = ActivityContent(state: SaleCountdownAttributes.ContentState(endsAt: sale.end), staleDate: sale.end)
        _ = try? Activity.request(attributes: attributes, content: content, pushType: nil)
    }
    #endif
}

import SwiftUI
import Shared

@main
struct iOSApp: App {
    init() {
        _ = MainViewControllerKt.sharedAppContainer()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in
                    IncomingSmsBridge.shared.ingestUrl(url: url.absoluteString)
                }
        }
    }
}

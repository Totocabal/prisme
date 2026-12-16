import AppKit
import ServiceManagement

@MainActor
final class Launcher: NSObject, NSApplicationDelegate, NSMenuDelegate {
    private let server = ServerController()
    private let menu = NSMenu(title: "Prisme")
    private let statusLine = NSMenuItem(title: "", action: nil, keyEquivalent: "")
    private var item: NSStatusItem!
    private var openItem: NSMenuItem!
    private var startItem: NSMenuItem!
    private var restartItem: NSMenuItem!
    private var stopItem: NSMenuItem!
    private var quitItem: NSMenuItem!
    private var addressItem: NSMenuItem!
    private var loginItem: NSMenuItem?
    private var operation: String?

    func applicationDidFinishLaunching(_ notification: Notification) {
        item = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
        if let button = item.button {
            button.title = "Prisme"
            button.toolTip = "Prisme"
            if let resource = Bundle.main.url(forResource: "MenuMark", withExtension: "pdf"),
               let image = NSImage(contentsOf: resource) {
                image.isTemplate = true
                image.size = NSSize(width: 16, height: 16)
                button.image = image
                button.imagePosition = .imageLeading
            }
            button.setAccessibilityLabel("Prisme")
        }

        menu.autoenablesItems = false
        menu.delegate = self
        statusLine.isEnabled = false
        menu.addItem(statusLine)
        menu.addItem(.separator())
        openItem = add("Ouvrir Prisme", #selector(openPrisme))
        addressItem = add("", #selector(copyAddress))
        addressItem.toolTip = "Adresse à saisir dans l’appli Prisme de la TV. Cliquer pour la copier."
        menu.addItem(.separator())
        startItem = add("Démarrer le serveur", #selector(start))
        restartItem = add("Redémarrer le serveur", #selector(restart))
        stopItem = add("Arrêter le serveur", #selector(stop))
        menu.addItem(.separator())
        if #available(macOS 13.0, *) {
            loginItem = add("Ouvrir à la connexion", #selector(toggleLogin))
            menu.addItem(.separator())
        }
        quitItem = add("Quitter le lanceur", #selector(quit))
        item.menu = menu
        refresh()
        closeOtherLaunchers()
        startAtLaunch()
    }

    /// Un seul lanceur : une ancienne copie ouverte ailleurs laisse sa place.
    private func closeOtherLaunchers() {
        guard let identifier = Bundle.main.bundleIdentifier else { return }
        NSRunningApplication.runningApplications(withBundleIdentifier: identifier)
            .filter { $0 != .current }
            .forEach { $0.terminate() }
    }

    /// Ouvrir Prisme suffit : le serveur démarre, et la configuration s’affiche la première fois.
    private func startAtLaunch() {
        switch server.status() {
        case .stopped:
            runOperation("Démarrage…") {
                try await self.server.start()
                if await self.server.setupCompleted() == false { self.openPrisme() }
            }
        case .jellyfin:
            replaceJellyfin()
        case .running, .conflict:
            break
        }
    }

    /// Rouvrir l’application depuis le Finder mène à l’interface.
    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows flag: Bool) -> Bool {
        if case .running = server.status() { openPrisme() }
        return false
    }

    private func add(_ title: String, _ action: Selector) -> NSMenuItem {
        let entry = NSMenuItem(title: title, action: action, keyEquivalent: "")
        entry.target = self
        menu.addItem(entry)
        return entry
    }

    func menuWillOpen(_ menu: NSMenu) {
        refresh()
    }

    private func refresh() {
        let available = operation == nil
        let state = available ? server.status() : nil
        let status: String
        switch state {
        case .running: status = "Serveur en cours"
        case .stopped: status = "Serveur arrêté"
        case .jellyfin: status = "Jellyfin en cours"
        case .conflict: status = "Port \(server.config.port) déjà utilisé"
        case nil: status = operation ?? ""
        }
        let running = if case .running = state { true } else { false }
        statusLine.title = status
        item.button?.toolTip = "Prisme · \(status)"
        openItem.isEnabled = running
        let replaceable = if case .jellyfin = state { true } else { false }
        startItem.title = replaceable ? "Remplacer Jellyfin par Prisme…" : "Démarrer le serveur"
        startItem.isEnabled = state == .stopped || replaceable
        let address = running ? server.config.networkAddress : nil
        addressItem.isHidden = address == nil
        addressItem.title = "Sur la TV : \(address ?? "")"
        if #available(macOS 13.0, *) {
            loginItem?.state = SMAppService.mainApp.status == .enabled ? .on : .off
        }
        restartItem.isEnabled = running
        stopItem.isEnabled = running
        quitItem.isEnabled = available
    }

    private func runOperation(_ state: String, _ action: @MainActor @escaping () async throws -> Void) {
        guard operation == nil else { return }
        operation = state
        refresh()
        Task {
            defer {
                operation = nil
                refresh()
            }
            do {
                try await action()
            } catch {
                let alert = NSAlert()
                alert.messageText = "Prisme"
                alert.informativeText = error.localizedDescription
                alert.alertStyle = .warning
                alert.addButton(withTitle: "OK")
                NSApp.activate(ignoringOtherApps: true)
                alert.runModal()
            }
        }
    }

    @objc private func openPrisme() {
        NSWorkspace.shared.open(server.config.home)
    }

    @objc private func copyAddress() {
        guard let address = server.config.networkAddress else { return }
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(address, forType: .string)
    }

    @objc private func toggleLogin() {
        guard #available(macOS 13.0, *) else { return }
        do {
            if SMAppService.mainApp.status == .enabled { try SMAppService.mainApp.unregister() }
            else { try SMAppService.mainApp.register() }
        } catch {
            SMAppService.openSystemSettingsLoginItems()
        }
        refresh()
    }

    private func replaceJellyfin() {
        let alert = NSAlert()
        alert.messageText = "Remplacer Jellyfin par Prisme ?"
        alert.informativeText = "Un serveur Jellyfin fonctionne déjà. Prisme l’arrête et prend sa place, "
            + "avec la même bibliothèque et les mêmes comptes. Les lectures en cours seront interrompues."
        alert.addButton(withTitle: "Remplacer")
        alert.addButton(withTitle: "Plus tard")
        NSApp.activate(ignoringOtherApps: true)
        guard alert.runModal() == .alertFirstButtonReturn else { return }
        runOperation("Démarrage…") { try await self.server.replaceJellyfin() }
    }

    @objc private func start() {
        if case .jellyfin = server.status() { return replaceJellyfin() }
        runOperation("Démarrage…") { try await self.server.start() }
    }

    @objc private func restart() {
        runOperation("Redémarrage…") { try await self.server.restart() }
    }

    @objc private func stop() {
        runOperation("Arrêt…") { try await self.server.stop() }
    }

    @objc private func quit() {
        NSApp.terminate(nil)
    }

    func applicationShouldTerminate(_ sender: NSApplication) -> NSApplication.TerminateReply {
        operation == nil ? .terminateNow : .terminateCancel
    }
}

@main
struct PrismeLauncher {
    @MainActor
    static func main() {
        let app = NSApplication.shared
        let launcher = Launcher()
        app.delegate = launcher
        app.setActivationPolicy(.accessory)
        app.run()
        withExtendedLifetime(launcher) {}
    }
}

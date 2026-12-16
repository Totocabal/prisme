import Darwin
import Foundation
import SystemConfiguration

struct ServerConfiguration {
    let binary: URL
    let ffmpeg: URL
    let web: URL
    let plugin: URL
    let data: URL
    let port: Int
    let basePath: String

    /// Tout ce qui s’exécute vient de Prisme.app ; seules les données restent dans le dossier de l’utilisateur.
    static func installed() -> Self {
        let resources = Bundle.main.resourceURL ?? Bundle.main.bundleURL
        let data = dataDirectory()
        let network = try? XMLDocument(
            contentsOf: data.appendingPathComponent("config/network.xml"),
            options: [.nodeLoadExternalEntitiesNever]
        )
        let settings = network?.rootElement()
        let port = settings?.elements(forName: "InternalHttpPort").first?.stringValue.flatMap(Int.init)
        let base = settings?.elements(forName: "BaseUrl").first?.stringValue ?? ""
        return Self(
            binary: resources.appendingPathComponent("Server/jellyfin"),
            ffmpeg: resources.appendingPathComponent("Server/ffmpeg"),
            web: resources.appendingPathComponent("Web"),
            plugin: resources.appendingPathComponent("Plugin"),
            data: data,
            port: port.flatMap { (1...65535).contains($0) ? $0 : nil } ?? 8096,
            basePath: base.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        )
    }

    /// Une bibliothèque Jellyfin déjà configurée est reprise sur place : ni copie, ni nouvelle analyse.
    private static func dataDirectory() -> URL {
        if let custom = ProcessInfo.processInfo.environment["PRISME_DATA"], !custom.isEmpty {
            return URL(fileURLWithPath: custom)
        }
        let files = FileManager.default
        let support = files.homeDirectoryForCurrentUser.appendingPathComponent("Library/Application Support")
        let own = support.appendingPathComponent("Prisme")
        let jellyfin = support.appendingPathComponent("jellyfin")
        func configured(_ folder: URL) -> Bool {
            files.fileExists(atPath: folder.appendingPathComponent("config/system.xml").path)
        }
        return !configured(own) && configured(jellyfin) ? jellyfin : own
    }

    var arguments: [String] {
        ["--webdir", web.path, "--ffmpeg", ffmpeg.path, "--datadir", data.path]
    }

    var log: URL {
        data.appendingPathComponent("log/prisme-launcher.log")
    }

    var origin: URL {
        var address = URLComponents()
        address.scheme = "http"
        address.host = "localhost"
        address.port = port
        address.path = basePath.isEmpty ? "/" : "/\(basePath)/"
        // Le schéma, l’hôte et le port sont fixés avant de construire l’URL.
        return address.url!
    }

    var home: URL {
        origin.appendingPathComponent("web/").appending(fragment: "/home")
    }

    /// Adresse à saisir dans l’appli TV, sur le même réseau.
    var networkAddress: String? {
        guard let host = Self.localAddress() else { return nil }
        return "http://\(host):\(port)" + (basePath.isEmpty ? "" : "/\(basePath)")
    }

    private static func localAddress() -> String? {
        // L’interface principale évite de proposer l’adresse d’un VPN ou d’une machine virtuelle.
        let global = SCDynamicStoreCopyValue(nil, "State:/Network/Global/IPv4" as CFString) as? [String: Any]
        guard let interface = global?["PrimaryInterface"] as? String,
              let state = SCDynamicStoreCopyValue(nil, "State:/Network/Interface/\(interface)/IPv4" as CFString) as? [String: Any]
        else { return nil }
        return (state["Addresses"] as? [String])?.first
    }

    func validate() throws {
        let files = FileManager.default
        guard files.isExecutableFile(atPath: binary.path), files.isExecutableFile(atPath: ffmpeg.path) else {
            throw LauncherIssue("Le serveur manque dans Prisme.app. Réinstalle le paquet Prisme.")
        }
        guard files.isReadableFile(atPath: web.appendingPathComponent("index.html").path) else {
            throw LauncherIssue("L’interface manque dans Prisme.app. Réinstalle le paquet Prisme.")
        }
    }

    /// Copie le plugin fourni s’il est absent ou plus ancien. Le témoin respecte une désinstallation volontaire.
    func installPlugin() throws {
        let files = FileManager.default
        let name = "Jellyfin.Plugin.PrismeMetadata.dll"
        let source = plugin.appendingPathComponent(name)
        guard files.fileExists(atPath: source.path) else { return }
        let folder = data.appendingPathComponent("plugins/Prisme Métadonnées_1.0.0.0")
        let target = folder.appendingPathComponent(name)
        let marker = data.appendingPathComponent("config/prisme-plugin-installe")
        func modified(_ url: URL) -> Date? {
            (try? files.attributesOfItem(atPath: url.path))?[.modificationDate] as? Date
        }
        if files.fileExists(atPath: target.path) {
            guard let new = modified(source), let old = modified(target), new.timeIntervalSince(old) > 1 else { return }
        } else if files.fileExists(atPath: marker.path) {
            return
        }
        try files.createDirectory(at: folder, withIntermediateDirectories: true)
        try files.createDirectory(at: marker.deletingLastPathComponent(), withIntermediateDirectories: true)
        let temporary = folder.appendingPathComponent(".prisme-\(UUID().uuidString)")
        try files.copyItem(at: source, to: temporary)
        _ = try files.replaceItemAt(target, withItemAt: temporary)
        try Data().write(to: marker)
    }
}

private extension URL {
    func appending(fragment: String) -> URL {
        var components = URLComponents(url: self, resolvingAgainstBaseURL: false)!
        components.fragment = fragment
        return components.url!
    }
}

struct LauncherIssue: LocalizedError {
    let errorDescription: String?

    init(_ message: String) {
        errorDescription = message
    }
}

struct ServerProcess: Equatable {
    let pid: pid_t
    private let startSeconds: UInt64
    private let startMicros: UInt64

    init?(_ pid: pid_t) {
        var info = proc_bsdinfo()
        let size = Int32(MemoryLayout<proc_bsdinfo>.size)
        guard pid > 1, proc_pidinfo(pid, PROC_PIDTBSDINFO, 0, &info, size) == size,
              info.pbi_uid == getuid(), info.pbi_status != SZOMB else {
            return nil
        }
        self.pid = pid
        startSeconds = info.pbi_start_tvsec
        startMicros = info.pbi_start_tvusec
    }

    var isAlive: Bool { Self(pid) == self }

    var executable: String? {
        var buffer = [CChar](repeating: 0, count: Int(MAXPATHLEN) * 4)
        guard proc_pidpath(pid, &buffer, UInt32(buffer.count)) > 0 else { return nil }
        return buffer.withUnsafeBufferPointer { String(cString: $0.baseAddress!) }
    }
}

enum ServerStatus: Equatable {
    case stopped
    case conflict
    /// Un Jellyfin classique de ce compte occupe le port : Prisme peut prendre sa place.
    case jellyfin(ServerProcess)
    case running(ServerProcess)
}

@MainActor
final class ServerController {
    let config: ServerConfiguration
    private var child: Process?
    private let session: URLSession

    init(config: ServerConfiguration = .installed()) {
        self.config = config
        let options = URLSessionConfiguration.ephemeral
        options.timeoutIntervalForRequest = 0.8
        options.timeoutIntervalForResource = 1.5
        session = URLSession(configuration: options)
    }

    func status() -> ServerStatus {
        let own = toolOutput("/usr/sbin/lsof", [
            "-nP", "-tiTCP:\(config.port)", "-sTCP:LISTEN"
        ]).split(whereSeparator: \.isWhitespace).compactMap { pid_t(String($0)) }
        let processes = own.compactMap(ServerProcess.init)
        if let process = processes.first(where: isPrisme) { return .running(process) }
        if let process = processes.first(where: isJellyfin) { return .jellyfin(process) }
        if !own.isEmpty { return .conflict }
        if let child, child.isRunning, let process = ServerProcess(child.processIdentifier) {
            return .running(process)
        }
        return portResponds() ? .conflict : .stopped
    }

    func start() async throws {
        switch status() {
        case .running: return
        case .conflict, .jellyfin: throw portConflict()
        case .stopped: break
        }

        try config.validate()
        try config.installPlugin()
        let files = FileManager.default
        try files.createDirectory(at: config.log.deletingLastPathComponent(), withIntermediateDirectories: true)
        if !files.fileExists(atPath: config.log.path) {
            guard files.createFile(atPath: config.log.path, contents: nil, attributes: [.posixPermissions: 0o600]) else {
                throw LauncherIssue("Impossible de créer le journal \(config.log.path).")
            }
        }
        let log = try FileHandle(forWritingTo: config.log)
        defer { try? log.close() }
        try log.seekToEnd()

        let process = Process()
        process.executableURL = config.binary
        process.arguments = config.arguments
        process.currentDirectoryURL = config.binary.deletingLastPathComponent()
        process.standardOutput = log
        process.standardError = log
        try process.run()
        child = process

        let deadline = ProcessInfo.processInfo.systemUptime + 120
        while ProcessInfo.processInfo.systemUptime < deadline {
            guard process.isRunning else {
                child = nil
                throw LauncherIssue("Le serveur s’est arrêté au démarrage (code \(process.terminationStatus)). Journal : \(config.log.path)")
            }
            if await setupCompleted() != nil { return }
            try await Task.sleep(nanoseconds: 300_000_000)
        }
        throw LauncherIssue("Le serveur n’a pas encore répondu. Vérifie le journal \(config.log.path).")
    }

    func stop() async throws {
        switch status() {
        case .stopped: return
        case .conflict, .jellyfin: throw portConflict()
        case .running(let process): try await terminate(process, expected: isPrisme)
        }
    }

    /// Arrête proprement le Jellyfin en cours, puis démarre Prisme sur la même bibliothèque.
    func replaceJellyfin() async throws {
        if case .jellyfin(let process) = status() { try await terminate(process, expected: isJellyfin) }
        try await start()
    }

    private func terminate(_ active: ServerProcess, expected: (ServerProcess) -> Bool) async throws {
        guard active.isAlive else { return }
        guard expected(active) else {
            throw LauncherIssue("Le processus a changé. Vérifie l’état du serveur avant de réessayer.")
        }
        if kill(active.pid, SIGTERM) != 0, errno != ESRCH {
            throw LauncherIssue("Impossible de demander l’arrêt du serveur.")
        }
        for _ in 0..<80 {
            if !active.isAlive, child?.isRunning != true {
                child = nil
                return
            }
            try await Task.sleep(nanoseconds: 250_000_000)
        }
        throw LauncherIssue("Le serveur met plus de temps que prévu à s’arrêter. Réessaie après l’arrêt.")
    }

    func restart() async throws {
        try await stop()
        try await start()
    }

    private func isPrisme(_ process: ServerProcess) -> Bool {
        guard process.executable == config.binary.resolvingSymlinksInPath().path else { return false }
        let command = toolOutput("/bin/ps", ["-ww", "-p", String(process.pid), "-o", "command="])
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return process.isAlive && command == ([config.binary.path] + config.arguments).joined(separator: " ")
    }

    private func isJellyfin(_ process: ServerProcess) -> Bool {
        process.isAlive && process.executable.map { URL(fileURLWithPath: $0).lastPathComponent } == "jellyfin"
    }

    /// nil tant que le serveur ne répond pas ; false quand le premier compte reste à créer.
    func setupCompleted() async -> Bool? {
        let url = config.origin.appendingPathComponent("System/Info/Public")
        guard let (data, response) = try? await session.data(from: url),
              (response as? HTTPURLResponse)?.statusCode == 200,
              let info = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        return info["StartupWizardCompleted"] as? Bool
    }

    private func portConflict() -> LauncherIssue {
        LauncherIssue("Le port \(config.port) est déjà utilisé. Ferme l’application qui l’utilise, puis démarre Prisme.")
    }

    private func portResponds() -> Bool {
        // Un autre compte peut détenir le port sans apparaître dans lsof.
        let fd = socket(AF_INET, SOCK_STREAM, 0)
        guard fd >= 0 else { return false }
        defer { close(fd) }
        var address = sockaddr_in()
        address.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        address.sin_family = sa_family_t(AF_INET)
        address.sin_port = in_port_t(config.port).bigEndian
        address.sin_addr.s_addr = inet_addr("127.0.0.1")
        _ = fcntl(fd, F_SETFL, O_NONBLOCK)
        let result = withUnsafePointer(to: &address) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                connect(fd, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        if result == 0 { return true }
        guard errno == EINPROGRESS else { return false }
        var descriptor = pollfd(fd: fd, events: Int16(POLLOUT), revents: 0)
        guard poll(&descriptor, 1, 120) > 0 else { return false }
        var error: Int32 = -1
        var length = socklen_t(MemoryLayout<Int32>.size)
        return getsockopt(fd, SOL_SOCKET, SO_ERROR, &error, &length) == 0 && error == 0
    }

    private func toolOutput(_ executable: String, _ arguments: [String]) -> String {
        let tool = Process()
        let pipe = Pipe()
        tool.executableURL = URL(fileURLWithPath: executable)
        tool.arguments = arguments
        tool.standardOutput = pipe
        tool.standardError = FileHandle.nullDevice
        do {
            try tool.run()
            let data = pipe.fileHandleForReading.readDataToEndOfFile()
            tool.waitUntilExit()
            return String(decoding: data, as: UTF8.self)
        } catch { return "" }
    }
}

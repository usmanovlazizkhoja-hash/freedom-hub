import Foundation
import Observation
import WebKit

@MainActor
@Observable
final class DownloadItem: Identifiable {
    enum State: Equatable { case running, done, failed, cancelled }

    let id = UUID()
    fileprivate(set) var name = "Файл"
    fileprivate(set) var file: URL?
    fileprivate(set) var fraction = 0.0
    fileprivate(set) var state = State.running
    @ObservationIgnored fileprivate var download: WKDownload?
    @ObservationIgnored fileprivate var observation: NSKeyValueObservation?
}

/// Saves files to the app's own folder, one subfolder for each download.
@MainActor
@Observable
final class Downloads: NSObject, WKDownloadDelegate {
    private(set) var items: [DownloadItem] = []
    private let folder: URL

    init(folder: URL = URL.documentsDirectory.appending(path: "Downloads", directoryHint: .isDirectory)) {
        self.folder = folder
        super.init()
        let manager = FileManager.default
        let folders = (try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: [.creationDateKey])) ?? []
        items = folders
            .sorted { Self.created($0) > Self.created($1) }
            .compactMap { folder in
                // The app was closed in the middle of this one.
                if manager.fileExists(atPath: Self.unfinished(folder).path(percentEncoded: false)) {
                    try? manager.removeItem(at: folder)
                    return nil
                }
                guard let file = try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil).first
                else { return nil }
                let item = DownloadItem()
                item.name = file.lastPathComponent
                item.file = file
                item.fraction = 1
                item.state = .done
                return item
            }
    }

    /// A file stays here until it is complete.
    private static func unfinished(_ folder: URL) -> URL {
        folder.appending(path: ".unfinished", directoryHint: .isDirectory)
    }

    private func own(_ item: DownloadItem) -> URL {
        folder.appending(path: item.id.uuidString, directoryHint: .isDirectory)
    }

    private static func created(_ url: URL) -> Date {
        (try? url.resourceValues(forKeys: [.creationDateKey]).creationDate) ?? .distantPast
    }

    func start(_ download: WKDownload) {
        let item = DownloadItem()
        item.download = download
        item.observation = download.progress.observe(\.fractionCompleted) { [weak item] progress, _ in
            let fraction = progress.fractionCompleted
            Task { @MainActor in item?.fraction = fraction }
        }
        download.delegate = self
        items.insert(item, at: 0)
    }

    func cancel(_ item: DownloadItem) {
        guard item.state == .running else { return }
        let download = item.download
        finish(item, .cancelled)
        download?.cancel { _ in }
    }

    func remove(_ item: DownloadItem) {
        cancel(item)
        deleteFile(of: item)
        items.removeAll { $0.id == item.id }
    }

    /// A site must not be able to choose a folder or a hidden name.
    nonisolated static func safeName(_ suggested: String) -> String {
        let cleaned = suggested
            .components(separatedBy: CharacterSet(charactersIn: "/\\:").union(.controlCharacters)).joined(separator: "_")
            .trimmingCharacters(in: CharacterSet(charactersIn: ". ").union(.whitespacesAndNewlines))
        guard !cleaned.isEmpty else { return "Файл" }
        guard cleaned.count > 120 else { return cleaned }
        let end = (cleaned as NSString).pathExtension
        return String(cleaned.prefix(100)) + (end.isEmpty || end.count > 15 ? "" : "." + end)
    }

    private func item(_ download: WKDownload) -> DownloadItem? { items.first { $0.download === download } }

    private func finish(_ item: DownloadItem, _ state: DownloadItem.State) {
        item.state = state
        item.observation = nil
        item.download = nil
        guard state == .done else { return deleteFile(of: item) }
        item.fraction = 1
    }

    private func deleteFile(of item: DownloadItem) {
        // A file from an earlier launch lives in a folder with that launch's name.
        let place = item.file?.deletingLastPathComponent() ?? own(item)
        try? FileManager.default.removeItem(at: place)
        item.file = nil
    }

    // MARK: WKDownloadDelegate

    func download(_ download: WKDownload, decideDestinationUsing response: URLResponse,
                  suggestedFilename: String, completionHandler: @escaping @MainActor (URL?) -> Void) {
        guard let item = item(download) else { return completionHandler(nil) }
        item.name = Self.safeName(suggestedFilename)
        let place = Self.unfinished(own(item))
        do {
            try FileManager.default.createDirectory(at: place, withIntermediateDirectories: true)
            completionHandler(place.appending(path: item.name))
        } catch {
            finish(item, .failed)
            completionHandler(nil)
        }
    }

    func downloadDidFinish(_ download: WKDownload) {
        guard let item = item(download) else { return }
        let place = Self.unfinished(own(item)), file = own(item).appending(path: item.name)
        do {
            try FileManager.default.moveItem(at: place.appending(path: item.name), to: file)
            try FileManager.default.removeItem(at: place)
            item.file = file
            finish(item, .done)
        } catch {
            finish(item, .failed)
        }
    }

    func download(_ download: WKDownload, didFailWithError error: Error, resumeData: Data?) {
        if let item = item(download) { finish(item, .failed) }
    }
}

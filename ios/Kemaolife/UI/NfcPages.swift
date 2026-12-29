import SwiftUI
import CoreNFC
import UIKit

struct NfcListView: View {
    @EnvironmentObject var model: AppModel
    @State private var scanning = false

    var body: some View {
        Group {
            if model.nfcTags.isEmpty {
                ContentUnavailableView {
                    Label("还没有标签", systemImage: "wave.3.right")
                } description: {
                    Text("读取碰一碰标签里的链接，保存后可在这里打开。")
                } actions: {
                    Button("添加 NFC 标签") { scanning = true }
                }
            } else {
                List {
                    ForEach(model.nfcTags) { tag in
                        Button {
                            if let url = URL(string: tag.uri) { UIApplication.shared.open(url) }
                        } label: {
                            ServiceRow(title: tag.name, subtitle: tag.uri, systemImage: "wave.3.right")
                        }
                    }
                    .onDelete { index in
                        model.nfcTags.remove(atOffsets: index)
                        NfcStore.save(model.nfcTags)
                    }
                }
            }
        }
        .navigationTitle("NFC")
        .serviceDestination()
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    scanning = true
                } label: {
                    Image(systemName: "plus")
                }
                .accessibilityLabel("添加 NFC 标签")
            }
        }
        .sheet(isPresented: $scanning) {
            NfcScanSheet { uri, name in
                let record = NfcTagRecord(
                    id: UUID().uuidString,
                    name: name,
                    uri: uri,
                    iconKey: "nfc",
                    createdAtMs: Date().timeIntervalSince1970 * 1000
                )
                model.nfcTags.append(record)
                NfcStore.save(model.nfcTags)
            }
        }
    }
}

struct NfcScanSheet: View {
    var onRead: (String, String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var message = "把标签靠近 iPhone 顶部"
    @State private var pendingURI = ""
    @State private var pendingName = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                Image(systemName: "wave.3.right.circle")
                    .font(.system(size: 56))
                    .foregroundStyle(.tint)
                    .padding(.top, 24)
                Text(message)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
                if pendingURI.isEmpty {
                    GlassActionButton(title: "开始读取", prominent: true) {
                        NfcReader.shared.begin { result in
                            switch result {
                            case .success(let uri):
                                pendingURI = uri
                                pendingName = URL(string: uri)?.host ?? "碰一碰标签"
                                message = "已读到链接，确认名称后保存。"
                            case .failure(let error):
                                message = error.localizedDescription
                            }
                        }
                    }
                } else {
                    TextField("标签名称", text: $pendingName)
                        .textFieldStyle(.roundedBorder)
                        .padding(.horizontal, 24)
                    Text(pendingURI)
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 24)
                    GlassActionButton(title: "保存", prominent: true) {
                        let name = pendingName.trimmingCharacters(in: .whitespacesAndNewlines)
                        onRead(pendingURI, name.isEmpty ? pendingURI : name)
                        dismiss()
                    }
                }
                Spacer()
            }
            .padding()
            .navigationTitle("读取 NFC 标签")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

final class NfcReader: NSObject, NFCNDEFReaderSessionDelegate {
    static let shared = NfcReader()
    private var session: NFCNDEFReaderSession?
    private var handler: ((Result<String, Error>) -> Void)?

    func begin(handler: @escaping (Result<String, Error>) -> Void) {
        self.handler = handler
        guard NFCNDEFReaderSession.readingAvailable else {
            handler(.failure(NSError(domain: "nfc", code: 1, userInfo: [NSLocalizedDescriptionKey: "此设备不支持 NFC 读取"])))
            return
        }
        session = NFCNDEFReaderSession(delegate: self, queue: nil, invalidateAfterFirstRead: true)
        session?.alertMessage = "靠近碰一碰标签"
        session?.begin()
    }

    func readerSession(_ session: NFCNDEFReaderSession, didInvalidateWithError error: Error) {}

    func readerSession(_ session: NFCNDEFReaderSession, didDetectNDEFs messages: [NFCNDEFMessage]) {
        for message in messages {
            for record in message.records {
                if let uri = Self.uri(from: record), Self.isSafe(uri) {
                    DispatchQueue.main.async { self.handler?(.success(uri)) }
                    return
                }
            }
        }
        DispatchQueue.main.async {
            self.handler?(.failure(NSError(domain: "nfc", code: 2, userInfo: [NSLocalizedDescriptionKey: "未读到可用链接"])))
        }
    }

    static func uri(from record: NFCNDEFPayload) -> String? {
        if record.typeNameFormat == .nfcWellKnown, record.type == Data([0x55]), record.payload.count > 1 {
            let prefixes = ["", "http://www.", "https://www.", "http://", "https://"]
            let code = Int(record.payload[0])
            let prefix = code < prefixes.count ? prefixes[code] : ""
            let rest = String(data: record.payload.dropFirst(), encoding: .utf8) ?? ""
            return prefix + rest
        }
        if record.typeNameFormat == .absoluteURI {
            return String(data: record.type, encoding: .utf8)
        }
        return nil
    }

    static func isSafe(_ uri: String) -> Bool {
        guard uri.count <= 4096, let url = URL(string: uri), let scheme = url.scheme?.lowercased() else { return false }
        let blocked = ["file", "content", "intent", "javascript", "data", "blob", "about", "vbscript"]
        if blocked.contains(scheme) { return false }
        if scheme == "http" || scheme == "https" { return !(url.host ?? "").isEmpty }
        return true
    }
}

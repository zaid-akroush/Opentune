import SwiftUI

/** Pair this iPhone with your other devices, and move the music between them. */
struct DevicesView: View {
    @EnvironmentObject private var connect: ConnectController
    @State private var link = ""
    @State private var invalid = false
    @State private var code = ""
    @State private var failed = false

    var body: some View {
        Form {
            if connect.paired {
                Section {
                    if connect.devices.isEmpty {
                        Text("Looking for your devices. Open OpenTune on them.").foregroundStyle(.secondary)
                    }
                    ForEach(connect.devices) { device in
                        VStack(alignment: .leading, spacing: 8) {
                            Text(device.name)
                            if let track = device.track {
                                Text("\(device.playing ? "Playing" : "Paused"): \(track.title)").font(.footnote).foregroundStyle(.secondary)
                            }
                            HStack {
                                Button("Play there") { connect.move(to: device) }
                                if device.track != nil { Button("Play here") { connect.playHere(from: device) } }
                            }
                            .buttonStyle(.bordered)
                        }
                    }
                } header: {
                    Text("Your devices")
                } footer: {
                    Text("This iPhone can be reached while OpenTune is open or playing.")
                }
                Section { Button("Disconnect this iPhone", role: .destructive) { connect.unpair() } }
            } else {
                Section {
                    TextField("8-digit code", text: $code)
                        .keyboardType(.numberPad)
                        .font(.title2.monospacedDigit())
                    Button(connect.joining ? "Waiting for your computer…" : "Connect") {
                        Task { failed = !(await connect.pair(code: code)) }
                    }
                    .disabled(connect.joining || code.filter(\.isNumber).count != 8)
                } footer: {
                    Text("On your computer, open OpenTune's Settings, choose Pair a phone with a code, then click Allow.")
                }
                Section {
                    TextField("Paste the pairing link", text: $link)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                    Button("Connect") { invalid = !connect.pair(link) }.disabled(link.isEmpty)
                } footer: {
                    Text("Or paste a pairing link from your computer.")
                }
            }
        }
        .navigationTitle("Devices")
        .alert("That isn't a pairing link", isPresented: $invalid) {}
        .alert("No answer. Check the code and click Allow on your computer.", isPresented: $failed) {}
        .alert(connect.notice ?? "", isPresented: Binding(get: { connect.notice != nil }, set: { if !$0 { connect.notice = nil } })) {}
    }
}

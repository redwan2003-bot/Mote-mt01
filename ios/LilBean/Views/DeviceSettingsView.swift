import SwiftUI

struct DeviceSettingsView: View {
    @ObservedObject var bt = LilBeanBluetoothManager.shared

    @AppStorage("obsidian_night_skin") private var obsidianSkin: Bool = false
    @AppStorage("feat_emergency_sos") private var emergencySosEnabled: Bool = true
    @AppStorage("feat_heartbeat") private var heartbeatSyncEnabled: Bool = true
    @AppStorage("feat_tamagotchi") private var tamagotchiCareEnabled: Bool = true
    @AppStorage("feat_mic_blow") private var micBlowPetEnabled: Bool = true
    @AppStorage("feat_love_notes") private var loveNotesEnabled: Bool = true
    @AppStorage("feat_decision") private var decisionMakerEnabled: Bool = true
    @AppStorage("feat_nightlight") private var nightlightEnabled: Bool = true
    @AppStorage("feat_ambient_sleep") private var ambientSleepEnabled: Bool = true
    @AppStorage("feat_separation_alert") private var separationAlertEnabled: Bool = true

    @State private var phoneInput: String = ""
    @State private var safetyGuardOpen: Bool = false
    @State private var showingUnpairAlert: Bool = false

    private var activeFeatureCount: Int {
        [
            emergencySosEnabled, heartbeatSyncEnabled, tamagotchiCareEnabled,
            micBlowPetEnabled, loveNotesEnabled, decisionMakerEnabled,
            nightlightEnabled, ambientSleepEnabled, separationAlertEnabled
        ].filter { $0 }.count
    }

    var body: some View {
        VStack(spacing: 12) {
            // 0. Hardware-Free Demo Simulator Card (For Testing Without Physical Circuit)
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(bt.isSimulatedDemo ? "● SIMULATED BEAN (DEMO ACTIVE)" : "○ HARDWARE-FREE DEMO MODE")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(bt.isSimulatedDemo ? LilBeanColors.emeraldLed : LilBeanColors.oledPhosphorWhite)
                        Text("Test 100% of connected features (Battery, Radar, Heartbeat, Notes, Video) with zero circuit connected")
                            .font(.system(size: 11))
                            .foregroundColor(LilBeanColors.oledPhosphorMuted)
                    }
                    Spacer()
                    Button(action: {
                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                        bt.toggleSimulatedDemo()
                    }) {
                        Text(bt.isSimulatedDemo ? "STOP DEMO" : "START DEMO")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(bt.isSimulatedDemo ? LilBeanColors.emeraldLed : LilBeanColors.warmCoralRose)
                            .cornerRadius(10)
                    }
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(
                RoundedRectangle(cornerRadius: 18)
                    .stroke(bt.isSimulatedDemo ? LilBeanColors.emeraldLed : LilBeanColors.deerflowTileBorder, lineWidth: 1)
            )

            // 1. Emergency SOS & Finder Phone Bento Card
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("EMERGENCY SOS & FINDER")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.oledPhosphorWhite)
                    Spacer()
                    Text(emergencySosEnabled ? "● ARMED" : "○ STANDBY")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(emergencySosEnabled ? LilBeanColors.signalCoral : LilBeanColors.oledPhosphorMuted)
                }

                HStack(spacing: 8) {
                    TextField("SOS / Finder Phone", text: $phoneInput)
                        .font(.system(size: 14, weight: .bold, design: .monospaced))
                        .keyboardType(.phonePad)
                        .foregroundColor(LilBeanColors.oledPhosphorWhite)
                        .padding(10)
                        .background(Color.white.opacity(0.06))
                        .cornerRadius(10)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1)
                        )

                    Button(action: {
                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                        bt.setFinderPhone(phoneInput)
                    }) {
                        Text("SYNC")
                            .font(.system(size: 12, weight: .bold, design: .monospaced))
                            .foregroundColor(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 11)
                            .background(LilBeanColors.warmCoralRose)
                            .cornerRadius(10)
                    }
                    .disabled(bt.connectionState != .authenticated || phoneInput.trimmingCharacters(in: .whitespaces).isEmpty)
                    .opacity(bt.connectionState == .authenticated ? 1.0 : 0.5)
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))

            // 2. DeerFlow 9/9 Feature Matrix Card
            VStack(alignment: .leading, spacing: 8) {
                Text("FEATURE MATRIX (\(activeFeatureCount)/9 ACTIVE)")
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundColor(LilBeanColors.warmCoralRose)

                matrixSwitchRow(title: "SOS LIFELINE", subtitle: "3s stealth squeeze & voice distress", isOn: $emergencySosEnabled)
                matrixSwitchRow(title: "HEARTBEAT SYNC", subtitle: "Couple tap explosions & return alerts", isOn: $heartbeatSyncEnabled)
                matrixSwitchRow(title: "POOKIE CARE", subtitle: "Affection meter & sleepy Zzz mood", isOn: $tamagotchiCareEnabled)
                matrixSwitchRow(title: "MIC BLOW-PET", subtitle: "INMP441 gentle breath petting", isOn: $micBlowPetEnabled)
                matrixSwitchRow(title: "LOVE NOTES", subtitle: "20 custom notes in ESP32 NVS", isOn: $loveNotesEnabled)
                matrixSwitchRow(title: "DATE SPINNER", subtitle: "OLED choice wheel mini-game", isOn: $decisionMakerEnabled)
                matrixSwitchRow(title: "NIGHTLIGHT", subtitle: "100% white OLED floodlight (22s)", isOn: $nightlightEnabled)
                matrixSwitchRow(title: "SLEEP 80MHZ", subtitle: "Low-power 0.5 FPS standby throttle", isOn: $ambientSleepEnabled)
                matrixSwitchRow(title: "20S ALARM", subtitle: "Phone alarm on >20s disconnect", isOn: $separationAlertEnabled)
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))

            // 3. Hardware Telemetry Readout
            if let info = bt.deviceInfo {
                VStack(alignment: .leading, spacing: 6) {
                    Text("DEVICE TELEMETRY")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.oledPhosphorMuted)
                    diagRow(label: "FIRMWARE", value: "v\(info.fwVersionStr) (\(info.fwVersionCode))")
                    diagRow(label: "HARDWARE", value: "\(info.hwModelStr) • \(String(format: "0x%04X", info.hardwareId))")
                    diagRow(label: "BOND STATUS", value: info.isOwnerBonded ? "BONDED" : "UNBONDED")
                }
                .padding(14)
                .background(LilBeanColors.deerflowTile)
                .cornerRadius(18)
                .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))
            }

            // 4. Option 02: Translucent Red Hinged Flip-Up Safety Guard
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(safetyGuardOpen ? "⚠ SAFETY GUARD OPEN" : "🔒 SAFETY GUARD COVER")
                            .font(.system(size: 12, weight: .bold, design: .monospaced))
                            .foregroundColor(safetyGuardOpen ? LilBeanColors.signalCoral : LilBeanColors.oledPhosphorWhite)
                        Text(safetyGuardOpen ? "Protected switch exposed — tap cover to lock" : "Flip up red guard to access Unpair")
                            .font(.system(size: 11))
                            .foregroundColor(LilBeanColors.oledPhosphorMuted)
                    }
                    Spacer()
                    Button(action: {
                        UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
                        withAnimation(.spring(response: 0.25, dampingFraction: 0.7)) {
                            safetyGuardOpen.toggle()
                        }
                    }) {
                        Text(safetyGuardOpen ? "CLOSE ▲" : "FLIP ▼")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(safetyGuardOpen ? LilBeanColors.signalCoral.opacity(0.3) : Color(hex: "B92B27").opacity(0.82))
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(LilBeanColors.signalCoral, lineWidth: 1.5))
                    }
                }

                if safetyGuardOpen {
                    Button(action: { showingUnpairAlert = true }) {
                        HStack {
                            Text("UNPAIR LIL BEAN ✕")
                                .font(.system(size: 12, weight: .bold, design: .monospaced))
                        }
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(LilBeanColors.signalCoral)
                        .cornerRadius(50)
                    }
                    .disabled(bt.connectionState != .authenticated)
                    .opacity(bt.connectionState == .authenticated ? 1.0 : 0.45)
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(
                RoundedRectangle(cornerRadius: 18)
                    .stroke(safetyGuardOpen ? LilBeanColors.signalCoral : LilBeanColors.deerflowTileBorder, lineWidth: 1)
            )
        }
        .onAppear {
            phoneInput = bt.customFinderPhone
        }
        .alert(isPresented: $showingUnpairAlert) {
            Alert(
                title: Text("Unpair Lil Bean?"),
                message: Text("This clears the security bond on Lil Bean and returns it to onboarding mode."),
                primaryButton: .destructive(Text("Unpair")) {
                    safetyGuardOpen = false
                    bt.unpair()
                },
                secondaryButton: .cancel()
            )
        }
    }

    private func matrixSwitchRow(title: String, subtitle: String, isOn: Binding<Bool>) -> some View {
        Button(action: {
            UISelectionFeedbackGenerator().selectionChanged()
            isOn.wrappedValue.toggle()
            bt.syncFeatureFlags()
        }) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 12, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.oledPhosphorWhite)
                    Text(subtitle)
                        .font(.system(size: 11))
                        .foregroundColor(LilBeanColors.oledPhosphorMuted)
                }
                Spacer()
                HStack(spacing: 5) {
                    Text(isOn.wrappedValue ? "ON" : "OFF")
                        .font(.system(size: 11, weight: .heavy, design: .monospaced))
                        .foregroundColor(isOn.wrappedValue ? .white : LilBeanColors.oledPhosphorMuted)
                    Circle()
                        .fill(isOn.wrappedValue ? Color.white : Color(hex: "5A5E6B"))
                        .frame(width: 8, height: 8)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 4)
                .background(isOn.wrappedValue ? LilBeanColors.signalCoral : Color(hex: "262830"))
                .clipShape(Capsule())
            }
            .padding(.vertical, 2)
        }
        .buttonStyle(.plain)
    }

    private func diagRow(label: String, value: String) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 11, design: .monospaced))
                .foregroundColor(LilBeanColors.oledPhosphorMuted)
            Spacer()
            Text(value)
                .font(.system(size: 11, weight: .bold, design: .monospaced))
                .foregroundColor(LilBeanColors.oledPhosphorWhite)
        }
    }
}

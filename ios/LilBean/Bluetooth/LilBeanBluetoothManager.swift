import UIKit
import Foundation
import CoreBluetooth
import UserNotifications
import Combine

enum ConnectionState {
    case disconnected
    case scanning
    case connecting
    case connectedUnauthenticated
    case authenticated
}

final class LilBeanBluetoothManager: NSObject, ObservableObject {
    static let shared = LilBeanBluetoothManager()

    // MARK: - Published Properties
    @Published var connectionState: ConnectionState = .disconnected
    @Published var deviceInfo: DeviceInfo?
    @Published var deviceStatus: DeviceStatus?
    @Published var currentMood: Mood = .normal
    @Published var gotchaExpression: GotchaExpression = .gotchaZero
    @Published var gotchaShader: GotchaShader = .none
    @Published var gotchaPack: GotchaPack = .all
    @Published var customFinderPhone: String = "01849630774"
    @Published var rssi: Int = 0
    @Published var isSeparationAlertActive: Bool = false
    @Published var snoozeUntil: Date?
    @Published var commandMessage: String?
    @Published var isSimulatedDemo: Bool = false
    private var intentionallyDisconnected = false
    private var demoRssiTimer: Timer?
    @Published var lastHeartbeatReturn: Date? = nil

    // MARK: - CoreBluetooth Properties
    private var centralManager: CBCentralManager!
    private var peripheral: CBPeripheral?

    private var charDeviceInfo: CBCharacteristic?
    private var charStatus: CBCharacteristic?
    private var charOwnerCtrl: CBCharacteristic?

    private var heartbeatTimer: Timer?
    private var separationTimer: Timer?
    private var disconnectedAt: Date?
    private var rssiTimer: Timer?

    private let restoreIdentifier = "LilBeanCentralManagerRestoreKey"
    private let savedPeripheralKey = "LilBeanSavedPeripheralUUID"
    private let finderPhoneStorageKey = "LilBeanCustomFinderPhone"

    override init() {
        super.init()
        if let savedPhone = UserDefaults.standard.string(forKey: finderPhoneStorageKey), !savedPhone.isEmpty {
            self.customFinderPhone = savedPhone
        }
        self.centralManager = CBCentralManager(
            delegate: self,
            queue: nil,
            options: [
                CBCentralManagerOptionRestoreStateKey: restoreIdentifier,
                CBCentralManagerOptionShowPowerAlertKey: true
            ]
        )
        requestNotificationPermission()
    }

    // MARK: - Public Actions

    func startScanning() {
        if isSimulatedDemo { disableSimulatedDemo() }
        guard centralManager.state == .poweredOn else { return }
        intentionallyDisconnected = false
        connectionState = .scanning
        centralManager.scanForPeripherals(
            withServices: [ProtocolConstants.serviceUUID],
            options: [CBCentralManagerScanOptionAllowDuplicatesKey: false]
        )
    }

    func toggleSimulatedDemo() {
        if isSimulatedDemo {
            disableSimulatedDemo()
        } else {
            enableSimulatedDemo()
        }
    }

    func enableSimulatedDemo() {
        centralManager.stopScan()
        if let p = peripheral {
            centralManager.cancelPeripheralConnection(p)
        }
        isSimulatedDemo = true
        intentionallyDisconnected = false
        isSeparationAlertActive = false
        connectionState = .authenticated
        rssi = -54
        deviceInfo = DeviceInfo(
            protocolVersion: 2,
            hardwareId: 0x4C42,
            fwVersionCode: 10001,
            fwVersionStr: "1.0.1-SIM",
            hwModelStr: "ESP32C3-SH1106 (DEMO)",
            maxOtaSlotSize: 1966080,
            isOwnerBonded: true,
            isPairingWindowOpen: false,
            isBatDividerPopulated: true,
            isRollbackEnabled: true
        )
        deviceStatus = DeviceStatus(
            protocolVersion: 2,
            batteryState: .ok,
            linkAuthState: .ownerAuthed,
            deviceMode: .normal,
            batteryMv: 4045,
            activeOtaSlot: 0,
            pendingVerify: false,
            uptimeSec: 128,
            ownerTag: Data(repeating: 0x42, count: 8),
            activeExpr: gotchaExpression,
            activeShader: gotchaShader,
            activePack: gotchaPack
        )
        commandMessage = "SIMULATED BEAN (DEMO) ONLINE — ALL CONTROLS ACTIVE"
        demoRssiTimer?.invalidate()
        demoRssiTimer = Timer.scheduledTimer(withTimeInterval: 2.0, repeats: true) { [weak self] _ in
            guard let self = self, self.isSimulatedDemo else { return }
            self.rssi = Int.random(in: -62 ... -48)
            if let st = self.deviceStatus {
                self.deviceStatus = DeviceStatus(
                    protocolVersion: st.protocolVersion,
                    batteryState: st.batteryState,
                    linkAuthState: st.linkAuthState,
                    deviceMode: st.deviceMode,
                    batteryMv: st.batteryMv,
                    activeOtaSlot: st.activeOtaSlot,
                    pendingVerify: st.pendingVerify,
                    uptimeSec: st.uptimeSec + 2,
                    ownerTag: st.ownerTag,
                    activeExpr: self.gotchaExpression,
                    activeShader: self.gotchaShader,
                    activePack: self.gotchaPack
                )
            }
        }
    }

    func disableSimulatedDemo() {
        demoRssiTimer?.invalidate()
        demoRssiTimer = nil
        isSimulatedDemo = false
        intentionallyDisconnected = true
        connectionState = .disconnected
        deviceInfo = nil
        deviceStatus = nil
        rssi = 0
        commandMessage = "Simulated demo ended."
    }

    func disconnect() {
        if isSimulatedDemo {
            disableSimulatedDemo()
            return
        }
        if let peripheral = peripheral {
            centralManager.cancelPeripheralConnection(peripheral)
        }
    }

    func setMood(_ mood: Mood) {
        sendOwnerCommand(ProtocolCodec.encodeSetMood(moodId: mood.rawValue)) { [weak self] in self?.currentMood = mood }
    }

    func setGotchaExpression(_ expr: GotchaExpression, liveOnly: Bool = false) {
        gotchaExpression = expr
        guard connectionState == .authenticated else { return }
        sendOwnerCommand(ProtocolCodec.encodeSetGotchaExpression(expr, liveOnly: liveOnly))
    }

    func setGotchaShader(_ shader: GotchaShader) {
        gotchaShader = shader
        guard connectionState == .authenticated else { return }
        sendOwnerCommand(ProtocolCodec.encodeSetShader(shader, liveOnly: false))
    }

    func setGotchaPack(_ pack: GotchaPack) {
        gotchaPack = pack
        if pack != .all && !pack.expressions.contains(gotchaExpression) {
            gotchaExpression = pack.expressions.first ?? .gotchaZero
        }
        guard connectionState == .authenticated else { return }
        sendOwnerCommand(ProtocolCodec.encodeSetPack(pack))
    }

    func setGotchaCombo(_ combo: GotchaComboConfig, previewNow: Bool, saveToNvs: Bool) {
        guard connectionState == .authenticated else { return }
        sendOwnerCommand(ProtocolCodec.encodeSetCombo(combo, previewNow: previewNow, saveToNvs: saveToNvs))
    }

    func syncServerTracker(ssid: String, pass: String, host: String, port: UInt16, token: String = "") {
        guard connectionState == .authenticated else { return }
        if !ssid.isEmpty {
            sendOwnerCommand(ProtocolCodec.encodeSetWifiCreds(ssid: ssid, pass: pass))
        }
        if !host.isEmpty {
            sendOwnerCommand(ProtocolCodec.encodeSetServerTarget(slot: 0, host: host, port: port, token: token))
        }
    }

    func setServerMonitor(enabled: Bool) {
        guard connectionState == .authenticated else { return }
        sendOwnerCommand(ProtocolCodec.encodeSetServerMonitor(enable: enabled))
    }

    func streamVideoFrame(_ xbm1024: Data) {
        if isSimulatedDemo { return }
        guard connectionState == .authenticated, let p = peripheral, let char = charOwnerCtrl else { return }
        let maxWrite = max(64, min(480, p.maximumWriteValueLength(for: .withoutResponse) - 8))
        let chunks = ProtocolCodec.encodeVideoFrameChunks(xbm1024, maxPayloadBytes: maxWrite, noAck: true)
        for pkt in chunks {
            p.writeValue(pkt, for: char, type: .withoutResponse)
        }
    }

    func stopVideoStream() {
        guard connectionState == .authenticated else { return }
        sendOwnerCommand(ProtocolCodec.encodeVideoClearStream(noAck: false))
    }

    func pingFind() {
        sendOwnerCommand(ProtocolCodec.encodePingFind())
    }

    func sendHeartbeat() {
        sendOwnerCommand(ProtocolCodec.encodeHeartbeatSend())
    }

    func setLoveNote(index: Int, text: String) {
        sendOwnerCommand(ProtocolCodec.encodeSetLoveNote(index: index, text: text))
    }

    func setDecisionChoices(_ choices: [String]) {
        sendOwnerCommand(ProtocolCodec.encodeSetDecision(choices: choices))
    }

    func setNightlight(enabled: Bool) {
        sendOwnerCommand(ProtocolCodec.encodeNightlight(enabled: enabled))
    }

    func setFinderPhone(_ phone: String) {
        let clean = phone.trimmingCharacters(in: .whitespacesAndNewlines)
        guard clean.range(of: "^[+]?[0-9][0-9 ()-]{2,17}$", options: .regularExpression) != nil else {
            commandMessage = "Enter a valid phone number (max 19 characters)."
            return
        }
        sendOwnerCommand(ProtocolCodec.encodeSetFinderPhone(phone: clean)) { [weak self] in
            guard let self = self else { return }
            self.customFinderPhone = clean
            UserDefaults.standard.set(clean, forKey: self.finderPhoneStorageKey)
        }
    }

    func unpair() {
        sendOwnerCommand(ProtocolCodec.encodeUnpairOwner()) { [weak self] in
            guard let self = self else { return }
            self.intentionallyDisconnected = true
            UserDefaults.standard.removeObject(forKey: self.savedPeripheralKey)
            self.cancelSeparationAlert()
            self.disconnect()
        }
    }

    func syncFeatureFlags() {
        let keys = ["feat_heartbeat", "feat_tamagotchi", "feat_mic_blow", "feat_love_notes",
                    "feat_decision", "feat_nightlight", "feat_ambient_sleep", "feat_emergency_sos"]
        var flags: UInt16 = 0
        for (index, key) in keys.enumerated() where featureEnabled(key) { flags |= UInt16(1 << index) }
        sendOwnerCommand(Data([ProtocolConstants.ownerOpSetFeatureFlags, UInt8(flags & 255), UInt8(flags >> 8)]))
    }

    func featureEnabled(_ key: String) -> Bool {
        (UserDefaults.standard.object(forKey: key) as? Bool) ?? true
    }

    func snoozeAlerts(hours: Int) {
        snoozeUntil = Calendar.current.date(byAdding: .hour, value: hours, to: Date())
        isSeparationAlertActive = false
        UNUserNotificationCenter.current().removeDeliveredNotifications(withIdentifiers: ["lilbean.separation"])
    }

    func clearSnooze() {
        snoozeUntil = nil
    }

    // MARK: - Private Helpers

    private var pendingCommands: [(data: Data, success: (() -> Void)?)] = []
    private var commandTimeout: Timer?

    private func sendOwnerCommand(_ data: Data, success: (() -> Void)? = nil) {
        if isSimulatedDemo {
            success?()
            if data.first != ProtocolConstants.ownerOpHeartbeatAck {
                commandMessage = "Simulated Bean confirmed command (0x\(String(format: "%02X", data.first ?? 0)))."
            }
            if data.first == ProtocolConstants.ownerOpHeartbeatSend {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) { [weak self] in
                    self?.lastHeartbeatReturn = Date()
                }
            }
            return
        }
        guard connectionState == .authenticated else {
            commandMessage = "Connect to Lil Bean before sending a command."
            return
        }
        pendingCommands.append((data, success))
        if pendingCommands.count == 1 { writeNextCommand() }
    }

    private func writeNextCommand() {
        guard let command = pendingCommands.first, let p = peripheral, let char = charOwnerCtrl else { return }
        p.writeValue(command.data, for: char, type: .withResponse)
        commandTimeout?.invalidate()
        commandTimeout = Timer.scheduledTimer(withTimeInterval: 5, repeats: false) { [weak self] _ in
            self?.finishCommand(ok: false)
        }
    }

    private func finishCommand(ok: Bool) {
        commandTimeout?.invalidate()
        guard !pendingCommands.isEmpty else { return }
        let command = pendingCommands.removeFirst()
        if ok { command.success?() }
        if command.data.first != ProtocolConstants.ownerOpHeartbeatAck {
            commandMessage = ok ? "Keychain confirmed the command." : "Command failed or timed out. Please retry."
        }
        writeNextCommand()
    }

    func peripheral(_ peripheral: CBPeripheral, didWriteValueFor characteristic: CBCharacteristic, error: Error?) {
        if characteristic.uuid == ProtocolConstants.charOwnerCtrlUUID && error != nil { finishCommand(ok: false) }
    }

    private func startHeartbeat() {
        heartbeatTimer?.invalidate()
        heartbeatTimer = Timer.scheduledTimer(withTimeInterval: 15.0, repeats: true) { [weak self] _ in
            guard let self = self, self.connectionState == .authenticated else { return }
            let now = Date()
            let epoch = Int64(now.timeIntervalSince1970)
            let tzSec = TimeZone.current.secondsFromGMT(for: now)
            let tzMin = Int16(tzSec / 60)
            let data = ProtocolCodec.encodeHeartbeatAck(unixEpochSec: epoch, tzOffsetMin: tzMin)
            self.sendOwnerCommand(data)
        }
    }

    private func startRssiPolling() {
        rssiTimer?.invalidate()
        rssiTimer = Timer.scheduledTimer(withTimeInterval: 2.0, repeats: true) { [weak self] _ in
            guard let self = self, self.connectionState == .authenticated, let p = self.peripheral else { return }
            p.readRSSI()
        }
    }

    private func handleDisconnection() {
        heartbeatTimer?.invalidate()
        rssiTimer?.invalidate()
        connectionState = .disconnected
        deviceStatus = nil
        charOwnerCtrl = nil
        charStatus = nil
        charDeviceInfo = nil
        commandTimeout?.invalidate()
        pendingCommands.removeAll()
        guard !intentionallyDisconnected else { return }

        // 20-second grace window before separation alert
        separationTimer?.invalidate()
        if disconnectedAt == nil { disconnectedAt = Date() }
        separationTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
            guard let self = self, self.connectionState != .authenticated,
                  self.featureEnabled("feat_separation_alert"),
                  UserDefaults.standard.string(forKey: self.savedPeripheralKey) != nil else { return }
            guard !self.isSeparationAlertActive, Date().timeIntervalSince(self.disconnectedAt ?? Date()) >= 20 else { return }
            if let snooze = self.snoozeUntil, snooze > Date() {
                return // Alerts snoozed
            }
            self.isSeparationAlertActive = true
            self.postSeparationNotification()
        }

        // Auto-reconnect in background
        startScanning()
    }

    private func requestNotificationPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
    }

    private func postSeparationNotification() {
        let content = UNMutableNotificationContent()
        content.title = "Lil Bean is out of range!"
        content.body = "Don't leave your bean behind! Last seen just now."
        content.sound = .default

        let request = UNNotificationRequest(identifier: "lilbean.separation", content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request, withCompletionHandler: nil)
    }

    private func cancelSeparationAlert() {
        disconnectedAt = nil
        separationTimer?.invalidate()
        isSeparationAlertActive = false
        UNUserNotificationCenter.current().removeDeliveredNotifications(withIdentifiers: ["lilbean.separation"])
    }
}

// MARK: - CBCentralManagerDelegate
extension LilBeanBluetoothManager: CBCentralManagerDelegate {
    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        if central.state == .poweredOn {
            if let savedId = UserDefaults.standard.string(forKey: savedPeripheralKey),
               let uuid = UUID(uuidString: savedId),
               let known = central.retrievePeripherals(withIdentifiers: [uuid]).first {
                self.peripheral = known
                self.peripheral?.delegate = self
                connectionState = .connecting
                central.connect(known, options: nil)
            } else {
                startScanning()
            }
        } else {
            connectionState = .disconnected
        }
    }

    func centralManager(_ central: CBCentralManager, willRestoreState dict: [String: Any]) {
        if let restoredPeripherals = dict[CBCentralManagerRestoredStatePeripheralsKey] as? [CBPeripheral],
           let first = restoredPeripherals.first {
            self.peripheral = first
            self.peripheral?.delegate = self
            connectionState = .connecting
        }
    }

    func centralManager(_ central: CBCentralManager, didDiscover peripheral: CBPeripheral, advertisementData: [String: Any], rssi RSSI: NSNumber) {
        if let savedId = UserDefaults.standard.string(forKey: savedPeripheralKey), savedId != peripheral.identifier.uuidString { return }
        self.peripheral = peripheral
        self.peripheral?.delegate = self
        self.rssi = RSSI.intValue
        central.stopScan()
        connectionState = .connecting
        central.connect(peripheral, options: nil)
    }

    func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        connectionState = .connectedUnauthenticated
        peripheral.discoverServices([ProtocolConstants.serviceUUID])
    }

    func centralManager(_ central: CBCentralManager, didDisconnectPeripheral peripheral: CBPeripheral, error: Error?) {
        handleDisconnection()
    }

    func centralManager(_ central: CBCentralManager, didFailToConnect peripheral: CBPeripheral, error: Error?) {
        handleDisconnection()
    }
}

// MARK: - CBPeripheralDelegate
extension LilBeanBluetoothManager: CBPeripheralDelegate {
    func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        guard let services = peripheral.services else { return }
        for service in services where service.uuid == ProtocolConstants.serviceUUID {
            peripheral.discoverCharacteristics([
                ProtocolConstants.charDeviceInfoUUID,
                ProtocolConstants.charStatusUUID,
                ProtocolConstants.charOwnerCtrlUUID
            ], for: service)
        }
    }

    func peripheral(_ peripheral: CBPeripheral, didDiscoverCharacteristicsFor service: CBService, error: Error?) {
        guard let chars = service.characteristics else { return }
        for char in chars {
            if char.uuid == ProtocolConstants.charDeviceInfoUUID {
                self.charDeviceInfo = char
                peripheral.readValue(for: char)
            } else if char.uuid == ProtocolConstants.charStatusUUID {
                self.charStatus = char
                peripheral.setNotifyValue(true, for: char)
                peripheral.readValue(for: char)
            } else if char.uuid == ProtocolConstants.charOwnerCtrlUUID {
                self.charOwnerCtrl = char
                peripheral.setNotifyValue(true, for: char)
            }
        }
    }

    func peripheral(_ peripheral: CBPeripheral, didUpdateNotificationStateFor characteristic: CBCharacteristic, error: Error?) {
        if error == nil && characteristic.uuid == ProtocolConstants.charStatusUUID && characteristic.isNotifying {
            peripheral.readValue(for: characteristic)
        }
    }

    func peripheral(_ peripheral: CBPeripheral, didUpdateValueFor characteristic: CBCharacteristic, error: Error?) {
        guard error == nil, let data = characteristic.value else { return }

        if characteristic.uuid == ProtocolConstants.charDeviceInfoUUID {
            if let info = ProtocolCodec.decodeDeviceInfo(data: data) {
                DispatchQueue.main.async {
                    self.deviceInfo = info
                }
            }
        } else if characteristic.uuid == ProtocolConstants.charStatusUUID {
            if let st = ProtocolCodec.decodeStatus(data: data) {
                DispatchQueue.main.async {
                    self.deviceStatus = st
                    self.gotchaExpression = st.activeExpr
                    self.gotchaShader = st.activeShader
                    self.gotchaPack = st.activePack
                    if st.linkAuthState == .authenticatedOwner {
                        let newlyAuthenticated = self.connectionState != .authenticated
                        self.connectionState = .authenticated
                        UserDefaults.standard.set(peripheral.identifier.uuidString, forKey: self.savedPeripheralKey)
                        self.cancelSeparationAlert()
                        if newlyAuthenticated {
                            self.startHeartbeat()
                            self.startRssiPolling()
                            self.syncFeatureFlags()
                        }
                    } else {
                        self.connectionState = .connectedUnauthenticated
                    }
                }
            }
        } else if characteristic.uuid == ProtocolConstants.charOwnerCtrlUUID {
            if data.count >= 2, let command = pendingCommands.first, data[0] == command.data.first {
                finishCommand(ok: data[1] == 0)
            } else if data.count >= 2 && data[0] == ProtocolConstants.ownerOpHeartbeatReturn {
                guard featureEnabled("feat_heartbeat") else { return }
                DispatchQueue.main.async {
                    self.lastHeartbeatReturn = Date()
                    self.postHeartbeatReturnNotification()
                }
            } else if data.count >= 2 && data[0] == ProtocolConstants.ownerOpEmergencySos {
                guard connectionState == .authenticated, featureEnabled("feat_emergency_sos") else { return }
                let triggerType = Int(data[1])
                DispatchQueue.main.async {
                    self.postEmergencySosNotification(triggerType: triggerType)
                    self.dispatchEmergencyWhatsApp(phone: self.customFinderPhone, triggerType: triggerType)
                }
            }
        }
    }

    private func postEmergencySosNotification(triggerType: Int) {
        let triggerDesc = triggerType == 1 ? "Acoustic Scream Distress" : "3s Stealth Panic Squeeze"
        let content = UNMutableNotificationContent()
        content.title = "🚨 EMERGENCY SOS TRIGGERED!"
        content.body = "Lil Bean triggered SOS via \(triggerDesc). Open your messaging app to contact someone; delivery is not confirmed."
        content.sound = .default
        let request = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request)
    }

    private func dispatchEmergencyWhatsApp(phone: String, triggerType: Int) {
        let triggerDesc = triggerType == 1 ? "Voice Distress ('Help/বাঁচাও')" : "Silent Stealth Squeeze"
        let msg = "জরুরি সাহায্য প্রয়োজন! আমি বিপদে আছি।\nট্রিগার: \(triggerDesc)\n(Lil Bean Emergency Lifeline)"
        let clean = phone.components(separatedBy: CharacterSet.decimalDigits.inverted).joined()
        let intl = clean.hasPrefix("01") ? "88" + clean : clean
        if let encoded = msg.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
           let url = URL(string: "https://api.whatsapp.com/send?phone=\(intl)&text=\(encoded)") {
            if UIApplication.shared.canOpenURL(url) {
                UIApplication.shared.open(url, options: [:], completionHandler: nil)
            }
        }
    }

    private func postHeartbeatReturnNotification() {
        let content = UNMutableNotificationContent()
        content.title = "Heartbeat Touch-Back 💕"
        content.body = "Tatai sent you a heartbeat back! 💕"
        content.sound = .default
        let request = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request)
    }

    func peripheral(_ peripheral: CBPeripheral, didReadRSSI RSSI: NSNumber, error: Error?) {
        DispatchQueue.main.async {
            self.rssi = RSSI.intValue
        }
    }
}

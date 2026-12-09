import SwiftUI
import PhotosUI

enum SplitChassisTab: String, CaseIterable {
    case home = "HOME"
    case play = "PLAY"
    case studio = "STUDIO"
    case safety = "SAFETY"
}

struct HomeView: View {
    @ObservedObject var bt = LilBeanBluetoothManager.shared
    @ObservedObject var beacon = BeaconRangingManager.shared

    @AppStorage("obsidian_night_skin") private var obsidianSkin: Bool = false
    @AppStorage("last_love_note_preview") private var lastLoveNotePreview: String = "FAVORITE HUMAN <3"
    @AppStorage("last_love_note_slot") private var lastLoveNoteSlot: Int = 0

    @State private var activeTab: SplitChassisTab = .home
    @State private var showingSnoozeSheet = false
    @State private var heartbeatSurge = false
    @State private var showingNoteSheet = false
    @State private var noteSlot = 0
    @State private var customNoteText = ""
    @State private var showingDecisionSheet = false
    @State private var decisionChoicesText = "Pizza, Boba, Coffee, Movie, Cuddles"
    @State private var selectedChoiceIdx = 1
    @State private var rotaryAngleDeg: Double = 72.0
    @State private var lastDetentBucket: Int = 5
    @State private var nightlightActive = false
    @State private var wifiStudioMode = false
    @State private var stippleScatter: Double = 0.0
    @State private var playRotaryMode: String = "SPINNER"
    @State private var activeComboSlot: Int = 0
    @State private var hbCombo: GotchaComboConfig = .defaultHeartbeat
    @State private var grCombo: GotchaComboConfig = .defaultGreeting
    @State private var armedStepIdx: Int? = nil
    @State private var previewPlaying: Bool = false
    @State private var previewExpr: GotchaExpression = .gotchaZero
    @State private var srvSsid: String = ""
    @State private var srvPass: String = ""
    @State private var srvHost: String = "192.168.1.100"
    @State private var srvPort: String = "9876"
    @State private var srvMonitorOn: Bool = false
    @State private var videoClipTitle: String = "BATMAN"
    @State private var videoFrames: [Data] = []
    @State private var videoFrameIdx: Int = 0
    @State private var videoPlaying: Bool = false
    @State private var videoInvert: Bool = false
    @State private var selectedPhotoItem: PhotosPickerItem? = nil

    private var parsedChoices: [String] {
        let items = decisionChoicesText.components(separatedBy: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        return items.isEmpty ? ["PIZZA", "BOBA", "COFFEE", "MOVIE"] : items
    }

    private var validDecisionChoices: Bool {
        let items = decisionChoicesText.components(separatedBy: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
        return (2...8).contains(items.count) && items.allSatisfy { !$0.isEmpty && $0.utf8.count <= 15 }
    }

    var body: some View {
        let chassisBg = obsidianSkin ? LilBeanColors.matteObsidian : LilBeanColors.ceramicStone

        VStack(spacing: 0) {
            // 1. TOP ZONE: Recessed Dot-Matrix OLED Window
            recessedOledWindow

            // 2. MIDDLE SEAM: 4 Flush Physical Piano Keys + Knurled Metallic Divider
            pianoKeyTabStrip

            // 3. BOTTOM ZONE: Speckled Ceramic Stone / Matte Obsidian Hardware Chassis
            ScrollView(showsIndicators: false) {
                VStack(spacing: 12) {
                    chassisHeaderBadge

                    if bt.isSeparationAlertActive {
                        separationAlertBanner
                    }

                    switch activeTab {
                    case .home:
                        homeChassisPanel
                    case .play:
                        playChassisPanel
                    case .studio:
                        studioChassisPanel
                    case .safety:
                        DeviceSettingsView()
                    }

                    chassisFooterScrews
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            }
            .background(chassisBg.ignoresSafeArea())
        }
        .background(chassisBg.ignoresSafeArea())
        .actionSheet(isPresented: $showingSnoozeSheet) {
            ActionSheet(
                title: Text("Snooze Separation Alerts"),
                message: Text("Temporarily mute out-of-range notifications for Lil Bean."),
                buttons: [
                    .default(Text("Mute for 1 Hour")) { bt.snoozeAlerts(hours: 1) },
                    .default(Text("Mute for 4 Hours")) { bt.snoozeAlerts(hours: 4) },
                    .default(Text("Mute for 16 Hours")) { bt.snoozeAlerts(hours: 16) },
                    bt.snoozeUntil != nil ? .destructive(Text("Turn Alerts Back On")) { bt.clearSnooze() } : nil,
                    .cancel()
                ].compactMap { $0 }
            )
        }
        .sheet(isPresented: $showingNoteSheet) {
            NavigationView {
                Form {
                    Section(header: Text("Slot (01 to 20)")) {
                        Picker("Note Slot", selection: $noteSlot) {
                            ForEach(0..<20, id: \.self) { idx in
                                Text(String(format: "Note #%02d", idx + 1)).tag(idx)
                            }
                        }
                    }
                    Section(header: Text("Custom Note Text (max 47 UTF-8 bytes)")) {
                        TextField("e.g. FAVORITE HUMAN <3", text: $customNoteText)
                    }
                }
                .navigationTitle("Write Love Note")
                .navigationBarItems(
                    leading: Button("Cancel") { showingNoteSheet = false },
                    trailing: Button("Sync to Bean") {
                        let trimmed = customNoteText.trimmingCharacters(in: .whitespacesAndNewlines)
                        if !trimmed.isEmpty {
                            bt.setLoveNote(index: noteSlot, text: trimmed)
                            lastLoveNotePreview = trimmed
                            lastLoveNoteSlot = noteSlot
                        }
                        showingNoteSheet = false
                    }
                    .disabled(
                        bt.connectionState != .authenticated ||
                        !bt.featureEnabled("feat_love_notes") ||
                        customNoteText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                        customNoteText.utf8.count > 47
                    )
                )
            }
        }
        .sheet(isPresented: $showingDecisionSheet) {
            NavigationView {
                Form {
                    Section(header: Text("Choices (comma-separated, 2-8 items)")) {
                        TextField("Pizza, Boba, Coffee, Movie, Cuddles", text: $decisionChoicesText)
                    }
                }
                .navigationTitle("Configure Spinner")
                .navigationBarItems(
                    leading: Button("Cancel") { showingDecisionSheet = false },
                    trailing: Button("Sync Spinner") {
                        let items = decisionChoicesText.components(separatedBy: ",")
                            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                            .filter { !$0.isEmpty }
                        if items.count >= 2 {
                            bt.setDecisionChoices(items)
                        }
                        showingDecisionSheet = false
                    }
                    .disabled(
                        bt.connectionState != .authenticated ||
                        !bt.featureEnabled("feat_decision") ||
                        !validDecisionChoices
                    )
                )
            }
        }
    }

    // MARK: - Top Recessed Dot-Matrix OLED Display

    private var recessedOledWindow: some View {
        let oledBg = obsidianSkin ? LilBeanColors.oledObsidian : LilBeanColors.oledEspresso
        let pct = bt.deviceStatus?.batteryPercentage ?? -1
        let mv = bt.deviceStatus?.batteryMv ?? 0
        let batStr = pct >= 0 ? "BAT \(pct)% • \(mv)mV" : "BAT --%"

        return VStack(spacing: 8) {
            HStack {
                HStack(spacing: 6) {
                    Circle()
                        .fill(bt.connectionState == .authenticated ? LilBeanColors.warmCoralRose : LilBeanColors.oledPhosphorMuted)
                        .frame(width: 7, height: 7)
                    Text("\(statusText.uppercased()) • \(batStr)")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.oledPhosphorMuted)
                }
                Spacer()
                Button(action: {
                    UISelectionFeedbackGenerator().selectionChanged()
                    obsidianSkin.toggle()
                }) {
                    Text(obsidianSkin ? "☾ OBSIDIAN" : "☀ STONE")
                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                        .foregroundColor(obsidianSkin ? LilBeanColors.champagneGold : LilBeanColors.oledPhosphorWhite)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(Color.white.opacity(0.08))
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(Color.white.opacity(0.16), lineWidth: 1))
                }
            }

            TimelineView(.animation) { timeline in
                let t = timeline.date.timeIntervalSinceReferenceDate
                Canvas { context, size in
                    let w = size.width
                    let h = size.height

                    // Subtle pixel grid
                    for gx in stride(from: 0.0, to: w, by: 5.0) {
                        var p = Path()
                        p.move(to: CGPoint(x: gx, y: 0))
                        p.addLine(to: CGPoint(x: gx, y: h))
                        context.stroke(p, with: .color(.white.opacity(0.03)), lineWidth: 1)
                    }

                    if nightlightActive && activeTab == .home {
                        let rect = CGRect(x: w * 0.06, y: h * 0.1, width: w * 0.88, height: h * 0.8)
                        context.fill(Path(roundedRect: rect, cornerRadius: 16), with: .color(LilBeanColors.oledPhosphorWhite))
                        return
                    }

                    switch activeTab {
                    case .home:
                        // Exact Original Green Lil Bean Mascot (#BCD6B0 Sage + #38271F Cocoa + #F6B397 Peach)
                        let beanSize = h * 0.88
                        let bx = w * 0.04
                        let by = (h - beanSize) / 2.0 + sin(t * 2.2) * 3.5

                        var beanPath = Path()
                        beanPath.move(to: CGPoint(x: bx + beanSize * 0.52, y: by + beanSize * 0.14))
                        beanPath.addCurve(
                            to: CGPoint(x: bx + beanSize * 0.83, y: by + beanSize * 0.55),
                            control1: CGPoint(x: bx + beanSize * 0.76, y: by + beanSize * 0.14),
                            control2: CGPoint(x: bx + beanSize * 0.86, y: by + beanSize * 0.32)
                        )
                        beanPath.addCurve(
                            to: CGPoint(x: bx + beanSize * 0.48, y: by + beanSize * 0.85),
                            control1: CGPoint(x: bx + beanSize * 0.80, y: by + beanSize * 0.78),
                            control2: CGPoint(x: bx + beanSize * 0.65, y: by + beanSize * 0.86)
                        )
                        beanPath.addCurve(
                            to: CGPoint(x: bx + beanSize * 0.19, y: by + beanSize * 0.54),
                            control1: CGPoint(x: bx + beanSize * 0.30, y: by + beanSize * 0.84),
                            control2: CGPoint(x: bx + beanSize * 0.18, y: by + beanSize * 0.72)
                        )
                        beanPath.addCurve(
                            to: CGPoint(x: bx + beanSize * 0.52, y: by + beanSize * 0.14),
                            control1: CGPoint(x: bx + beanSize * 0.20, y: by + beanSize * 0.38),
                            control2: CGPoint(x: bx + beanSize * 0.31, y: by + beanSize * 0.14)
                        )
                        beanPath.closeSubpath()

                        context.fill(beanPath, with: .color(Color(hex: "BCD6B0")))
                        context.stroke(beanPath, with: .color(Color(hex: "38271F")), lineWidth: beanSize * 0.032)

                        // Peach Blush
                        let blushRect = CGRect(x: bx + beanSize * 0.63, y: by + beanSize * 0.555, width: beanSize * 0.105, height: beanSize * 0.062)
                        context.fill(Path(ellipseIn: blushRect), with: .color(Color(hex: "F6B397")))

                        // Eyes + Catchlights
                        let eyeRX = beanSize * 0.040
                        let eyeRY = beanSize * 0.052
                        for exFrac in [0.40, 0.61] {
                            let ex = bx + beanSize * exFrac
                            let ey = by + beanSize * 0.48
                            let eRect = CGRect(x: ex - eyeRX, y: ey - eyeRY, width: eyeRX * 2, height: eyeRY * 2)
                            context.fill(Path(roundedRect: eRect, cornerRadius: eyeRX), with: .color(Color(hex: "38271F")))
                            let cR = eyeRX * 0.34
                            let cRect = CGRect(x: ex - eyeRX * 0.28 - cR, y: ey - eyeRY * 0.35 - cR, width: cR * 2, height: cR * 2)
                            context.fill(Path(ellipseIn: cRect), with: .color(Color(hex: "FFF7ED")))
                        }

                        // Right Half: DeerFlow Coral-Rose ECG Wave
                        let startX = w * 0.56
                        let stepX = (w * 0.40) / 26.0
                        let boost = heartbeatSurge ? 1.7 : 1.0
                        for i in 0...26 {
                            let rel = i - 13
                            let wy: Double
                            switch rel {
                            case -1: wy = 10.0
                            case 0:  wy = -26.0 * boost
                            case 1:  wy = 20.0 * boost
                            case 2:  wy = -10.0 * boost
                            default: wy = sin(t * 4.0 + Double(i) * 0.5) * 2.0
                            }
                            let dotRect = CGRect(x: startX + Double(i) * stepX - 2.0, y: h * 0.52 + wy - 2.0, width: 4.0, height: 4.0)
                            let hot = abs(rel) <= 2 || heartbeatSurge
                            context.fill(
                                Path(ellipseIn: dotRect),
                                with: .color(hot ? LilBeanColors.warmCoralRose : LilBeanColors.oledPhosphorMuted.opacity(0.65))
                            )
                        }

                    case .play:
                        // Stippled Particle Vortex Ring driven by Rotary Dial
                        let cx = w * 0.5
                        let cy = h * 0.5
                        let rot = rotaryAngleDeg * .pi / 180.0
                        for i in 0..<140 {
                            let ang = Double(i) * 0.21 + rot + t * 0.5
                            let r = h * 0.35 + sin(Double(i) * 1.9 + rot * 2.0) * (10.0 + stippleScatter * 22.0)
                            let accent = i % 8 == 0
                            let sz = accent ? 4.4 : 2.8
                            let rect = CGRect(x: cx + cos(ang) * r - sz / 2, y: cy + sin(ang) * r - sz / 2, width: sz, height: sz)
                            context.fill(
                                Path(ellipseIn: rect),
                                with: .color(accent ? LilBeanColors.warmCoralRose : LilBeanColors.oledPhosphorWhite.opacity(0.85))
                            )
                        }

                    case .studio:
                        if videoPlaying && !videoFrames.isEmpty {
                            drawXbmOledPreview(
                                context: &context,
                                size: size,
                                xbm: videoFrames[videoFrameIdx % videoFrames.count]
                            )
                        } else if !wifiStudioMode {
                            drawGotchaOledPreview(
                                context: &context,
                                size: size,
                                expr: previewPlaying ? previewExpr : bt.gotchaExpression,
                                shader: bt.gotchaShader,
                                t: t
                            )
                        } else {
                            // Spectrum Bars + Rotating 3D Cube Preview
                            for c in 0..<12 {
                                let bh = Int(3.0 + abs(sin(t * 3.0 + Double(c) * 0.7)) * 8.0)
                                for r in 0..<bh {
                                    let col = r >= bh - 2 ? LilBeanColors.warmCoralRose : LilBeanColors.oledPhosphorWhite
                                    let rect = CGRect(x: w * 0.06 + Double(c) * 11.0, y: h * 0.85 - Double(r) * 9.0, width: 4.4, height: 4.4)
                                    context.fill(Path(ellipseIn: rect), with: .color(col))
                                }
                            }
                            let mRect = CGRect(
                                x: w * 0.76 + sin(t * 2.4) * 14.0 - 4.5,
                                y: h * 0.50 + cos(t * 1.9) * 12.0 - 4.5,
                                width: 9.0,
                                height: 9.0
                            )
                            context.fill(Path(ellipseIn: mRect), with: .color(LilBeanColors.warmCoralRose))
                            let boxRect = CGRect(x: w * 0.64, y: h * 0.24, width: h * 0.52, height: h * 0.52)
                            context.stroke(Path(boxRect), with: .color(LilBeanColors.oledPhosphorMuted.opacity(0.6)), lineWidth: 1.2)
                        }

                    case .safety:
                        let cx = w * 0.5
                        let cy = h * 0.5
                        for r in [h * 0.16, h * 0.30, h * 0.42] {
                            let ring = CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2)
                            context.stroke(Path(ellipseIn: ring), with: .color(LilBeanColors.signalCoral.opacity(0.45)), style: StrokeStyle(lineWidth: 2, dash: [3, 5]))
                        }
                        context.fill(Path(ellipseIn: CGRect(x: cx - 6, y: cy - 6, width: 12, height: 12)), with: .color(LilBeanColors.signalCoral))
                    }
                }
                .frame(height: 132)
                .contentShape(Rectangle())
                .onTapGesture(count: 2) {
                    if bt.connectionState == .authenticated && bt.featureEnabled("feat_heartbeat") {
                        UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
                        bt.sendHeartbeat()
                        heartbeatSurge = true
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) { heartbeatSurge = false }
                    }
                }
                .onTapGesture(count: 1) {
                    if activeTab == .home {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        let list = bt.gotchaPack.expressions
                        let curIdx = list.firstIndex(of: bt.gotchaExpression) ?? 0
                        let next = list[(curIdx + 1) % list.count]
                        bt.setGotchaExpression(next, liveOnly: false)
                    }
                }
                .onLongPressGesture {
                    if activeTab == .home && bt.connectionState == .authenticated && bt.featureEnabled("feat_nightlight") {
                        UIImpactFeedbackGenerator(style: .rigid).impactOccurred()
                        nightlightActive.toggle()
                        bt.setNightlight(enabled: nightlightActive)
                    }
                }
            }

            HStack {
                Text(oledBottomTitle)
                    .font(.system(size: 12, weight: .bold, design: .monospaced))
                    .foregroundColor(LilBeanColors.oledPhosphorWhite)
                    .lineLimit(1)
                Spacer()
                Text(bt.rssi != 0 ? "\(bt.rssi) dBm" : bt.gotchaExpression.shortLabel)
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundColor(LilBeanColors.warmCoralRose)
            }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 12)
        .background(oledBg)
    }

    private var oledBottomTitle: String {
        switch activeTab {
        case .home:
            return nightlightActive ? "100% WHITE OLED FLOODLIGHT" : "POOKIE • AFFECTION 92% ♥♥♥"
        case .play:
            if playRotaryMode == "MOOD" {
                return String(format: "GOTCHA // #%02d %@", bt.gotchaExpression.rawValue, bt.gotchaExpression.shortLabel)
            }
            let choice = parsedChoices[selectedChoiceIdx % parsedChoices.count].uppercased()
            return "DATE SPINNER // \(choice)"
        case .studio:
            if previewPlaying {
                return "▶ COMBO PREVIEW // \(previewExpr.shortLabel)"
            }
            return wifiStudioMode ? "WIFI WS: PORT 81 • 0ms" : "GOTCHA // \(bt.gotchaExpression.shortLabel) • \(bt.gotchaShader.label)"
        case .safety:
            return "SOS ● ARMED • \(bt.customFinderPhone)"
        }
    }

    // MARK: - Center Flush Piano-Key Tab Strip + Ribbed Divider

    private var pianoKeyTabStrip: some View {
        VStack(spacing: 0) {
            HStack(spacing: 1) {
                ForEach(SplitChassisTab.allCases, id: \.self) { tab in
                    let selected = activeTab == tab
                    Button(action: {
                        UIImpactFeedbackGenerator(style: .rigid).impactOccurred()
                        activeTab = tab
                        stippleScatter = 1.0
                        withAnimation(.easeOut(duration: 0.42)) {
                            stippleScatter = 0.0
                        }
                    }) {
                        VStack(spacing: 6) {
                            Text(tab.rawValue)
                                .font(.system(size: 12, weight: .bold, design: .monospaced))
                                .foregroundColor(
                                    obsidianSkin
                                        ? (selected ? LilBeanColors.oledPhosphorWhite : LilBeanColors.oledPhosphorMuted)
                                        : LilBeanColors.stoneInk
                                )
                            Capsule()
                                .fill(selected ? LilBeanColors.warmCoralRose : (obsidianSkin ? Color(hex: "14151A") : Color(hex: "B7AFA7")))
                                .frame(width: 24, height: 3.5)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.top, selected ? 13 : 11)
                        .padding(.bottom, selected ? 9 : 11)
                        .background(
                            LinearGradient(
                                colors: obsidianSkin
                                    ? (selected ? [Color(hex: "1A1C22"), Color(hex: "262932")] : [Color(hex: "2D303B"), Color(hex: "1F2129")])
                                    : (selected ? [Color(hex: "CEC8C0"), Color(hex: "DED9D2")] : [Color(hex: "F1EEE9"), Color(hex: "DCD6CE")]),
                                startPoint: .top,
                                endPoint: .bottom
                            )
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
            .background(obsidianSkin ? Color(hex: "0A0A0D") : Color(hex: "8C837B"))

            Rectangle()
                .fill(obsidianSkin ? Color(hex: "1E2027") : Color(hex: "B3ABA2"))
                .frame(height: 9)
        }
    }

    // MARK: - Chassis Panels

    private var chassisHeaderBadge: some View {
        HStack {
            Circle()
                .fill(obsidianSkin ? Color(hex: "0D0E11") : Color(hex: "ABA39B"))
                .frame(width: 9, height: 9)
            Spacer()
            Text(obsidianSkin ? "LB-01 • NIGHT" : "LB-01 • TATAI")
                .font(.system(size: 10, weight: .bold, design: .monospaced))
                .tracking(1.2)
                .foregroundColor(obsidianSkin ? LilBeanColors.champagneGold : Color(hex: "4A413D"))
                .padding(.horizontal, 12)
                .padding(.vertical, 3)
                .background(obsidianSkin ? Color(hex: "101115") : Color(hex: "DCD7D0"))
                .clipShape(Capsule())
                .overlay(
                    Capsule().stroke(
                        obsidianSkin ? LilBeanColors.champagneGold.opacity(0.45) : LilBeanColors.ceramicStoneBorder,
                        lineWidth: 1
                    )
                )
            Spacer()
            Circle()
                .fill(obsidianSkin ? Color(hex: "0D0E11") : Color(hex: "ABA39B"))
                .frame(width: 9, height: 9)
        }
    }

    private var chassisFooterScrews: some View {
        HStack {
            Circle()
                .fill(obsidianSkin ? Color(hex: "0D0E11") : Color(hex: "ABA39B"))
                .frame(width: 9, height: 9)
            Spacer()
            Capsule()
                .fill((obsidianSkin ? Color(hex: "2A2D36") : Color(hex: "ABA39B")).opacity(0.7))
                .frame(width: 34, height: 3)
            Spacer()
            Circle()
                .fill(obsidianSkin ? Color(hex: "0D0E11") : Color(hex: "ABA39B"))
                .frame(width: 9, height: 9)
        }
        .padding(.top, 4)
    }

    private var homeChassisPanel: some View {
        VStack(spacing: 12) {
            HStack(spacing: 10) {
                // 04 LOVE NOTE Bento Tile
                Button(action: { showingNoteSheet = true }) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("LOVE NOTE")
                                .font(.system(size: 10, design: .monospaced))
                                .foregroundColor(LilBeanColors.oledPhosphorMuted)
                            Spacer()
                            Text(String(format: "%02d/20", lastLoveNoteSlot + 1))
                                .font(.system(size: 10, weight: .bold, design: .monospaced))
                                .foregroundColor(LilBeanColors.warmCoralRose)
                        }
                        Text("♥")
                            .font(.system(size: 22))
                            .foregroundColor(LilBeanColors.warmCoralRose)
                        Text("\"\(lastLoveNotePreview)\"")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(LilBeanColors.oledPhosphorWhite)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                    }
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(LilBeanColors.deerflowTile)
                    .cornerRadius(18)
                    .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))
                }
                .buttonStyle(.plain)

                // 06 NIGHTLIGHT Bento Tile
                Button(action: {
                    guard bt.connectionState == .authenticated && bt.featureEnabled("feat_nightlight") else { return }
                    UISelectionFeedbackGenerator().selectionChanged()
                    nightlightActive.toggle()
                    bt.setNightlight(enabled: nightlightActive)
                }) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("NIGHTLIGHT")
                                .font(.system(size: 10, design: .monospaced))
                                .foregroundColor(LilBeanColors.oledPhosphorMuted)
                            Spacer()
                            Circle()
                                .fill(nightlightActive ? Color.white : Color(hex: "434652"))
                                .frame(width: 7, height: 7)
                        }
                        Text(nightlightActive ? "☀" : "☼")
                            .font(.system(size: 22))
                            .foregroundColor(LilBeanColors.oledPhosphorWhite)
                        Text(nightlightActive ? "ACTIVE • 22S" : "22S FLOOD")
                            .font(.system(size: 10, weight: .heavy, design: .monospaced))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 5)
                            .background(nightlightActive ? LilBeanColors.signalCoral : Color(hex: "252730"))
                            .clipShape(Capsule())
                    }
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(LilBeanColors.deerflowTile)
                    .cornerRadius(18)
                    .overlay(
                        RoundedRectangle(cornerRadius: 18)
                            .stroke(nightlightActive ? LilBeanColors.warmCoralRose : LilBeanColors.deerflowTileBorder, lineWidth: 1)
                    )
                }
                .buttonStyle(.plain)
                .task(id: nightlightActive) {
                    if nightlightActive {
                        try? await Task.sleep(nanoseconds: 22_000_000_000)
                        nightlightActive = false
                    }
                }
            }

            // Centerpiece Tactile SEND HEART ♥ Button
            tactileButton(
                title: bt.featureEnabled("feat_heartbeat") ? "SEND HEART" : "HEARTBEAT OFF",
                icon: "♥",
                enabled: bt.connectionState == .authenticated && bt.featureEnabled("feat_heartbeat")
            ) {
                UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
                bt.sendHeartbeat()
                heartbeatSurge = true
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) {
                    heartbeatSurge = false
                }
            }

            if let lastReturn = bt.lastHeartbeatReturn {
                Text("TATAI SENT A HEARTBEAT BACK AT \(lastReturn, style: .time) ♥")
                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                    .foregroundColor(LilBeanColors.warmCoralRose)
            }

            HStack(spacing: 10) {
                tactileButton(title: "FIND BEAN", icon: "🔔", enabled: bt.connectionState == .authenticated) {
                    bt.pingFind()
                }
                tactileButton(title: bt.snoozeUntil != nil ? "MUTED" : "SNOOZE", icon: "🔕", enabled: true) {
                    showingSnoozeSheet = true
                }
            }
        }
    }

    // MARK: - Play Tab (Option 02 Haptic 15° Detent Rotary Dial)

    private var playChassisPanel: some View {
        VStack(spacing: 14) {
            HStack(spacing: 8) {
                ForEach(["SPINNER", "MOOD"], id: \.self) { mode in
                    let active = playRotaryMode == mode
                    Button(action: {
                        UISelectionFeedbackGenerator().selectionChanged()
                        playRotaryMode = mode
                    }) {
                        Text(mode)
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(active ? .white : LilBeanColors.oledPhosphorMuted)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(active ? LilBeanColors.warmCoralRose : LilBeanColors.deerflowTile)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }

            ZStack {
                // 24 Detent Ticks
                ForEach(0..<24, id: \.self) { i in
                    let activeTick = Int(((rotaryAngleDeg.truncatingRemainder(dividingBy: 360) + 360).truncatingRemainder(dividingBy: 360)) / 15.0) % 24
                    let lit = abs(i - activeTick) <= 1
                    Capsule()
                        .fill(lit ? LilBeanColors.warmCoralRose : (obsidianSkin ? Color.white.opacity(0.22) : LilBeanColors.stoneInk.opacity(0.25)))
                        .frame(width: lit ? 3 : 1.5, height: 10)
                        .offset(y: -84)
                        .rotationEffect(.degrees(Double(i) * 15.0))
                }

                // Tactile Rotary Knob
                Circle()
                    .fill(
                        RadialGradient(
                            colors: obsidianSkin
                                ? [Color(hex: "323542"), Color(hex: "1B1D24")]
                                : [Color(hex: "EFEDE8"), Color(hex: "C8C1B8")],
                            center: .center,
                            startRadius: 5,
                            endRadius: 70
                        )
                    )
                    .frame(width: 132, height: 132)
                    .shadow(color: .black.opacity(0.28), radius: 8, x: 0, y: 5)
                    .overlay(
                        ZStack {
                            Capsule()
                                .fill(obsidianSkin ? Color(hex: "4A4F60") : Color(hex: "AFA79E"))
                                .frame(width: 8, height: 96)
                            Circle()
                                .fill(LilBeanColors.warmCoralRose)
                                .frame(width: 9, height: 9)
                                .offset(y: -44)
                        }
                        .rotationEffect(.degrees(rotaryAngleDeg))
                    )
                    .gesture(
                        DragGesture(minimumDistance: 2)
                            .onChanged { value in
                                let dx = value.location.x - 66.0
                                let dy = value.location.y - 66.0
                                let deg = atan2(dy, dx) * 180.0 / .pi + 90.0
                                let norm = (deg.truncatingRemainder(dividingBy: 360.0) + 360.0).truncatingRemainder(dividingBy: 360.0)
                                rotaryAngleDeg = norm
                                let bucket = Int((norm / 15.0).rounded())
                                if bucket != lastDetentBucket {
                                    lastDetentBucket = bucket
                                    UISelectionFeedbackGenerator().selectionChanged()
                                    if playRotaryMode == "MOOD" {
                                        let allExpr = GotchaExpression.allCases
                                        let idx = min(allExpr.count - 1, Int((norm / 360.0) * Double(allExpr.count)))
                                        bt.setGotchaExpression(allExpr[idx], liveOnly: true)
                                    } else {
                                        let count = max(1, parsedChoices.count)
                                        selectedChoiceIdx = min(count - 1, Int((norm / 360.0) * Double(count)))
                                    }
                                }
                            }
                    )
                    .onTapGesture {
                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                        if playRotaryMode == "MOOD" {
                            bt.setGotchaExpression(bt.gotchaExpression, liveOnly: false)
                        } else {
                            selectedChoiceIdx = Int.random(in: 0..<parsedChoices.count)
                            withAnimation(.spring(response: 0.45, dampingFraction: 0.7)) {
                                rotaryAngleDeg += 165.0
                            }
                        }
                    }
            }
            .frame(height: 196)

            HStack(spacing: 10) {
                tactileButton(title: "CHOICES", icon: "🎲", enabled: true) {
                    showingDecisionSheet = true
                }
                tactileButton(title: "LOVE NOTE", icon: "💌", enabled: true) {
                    showingNoteSheet = true
                }
            }
        }
    }

    // MARK: - Studio Tab (Mood Matrix + OLED Studio + Proximity Radar)

    private var studioChassisPanel: some View {
        let editingCombo = activeComboSlot == 0 ? hbCombo : grCombo

        return VStack(spacing: 12) {
            // 08 Personality Pack & Post-Processing Shader
            VStack(alignment: .leading, spacing: 8) {
                Text("08 // PERSONALITY PACK & SHADER")
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundColor(LilBeanColors.warmCoralRose)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(GotchaPack.allCases) { pack in
                            let selected = bt.gotchaPack == pack
                            Button(action: {
                                UISelectionFeedbackGenerator().selectionChanged()
                                bt.setGotchaPack(pack)
                            }) {
                                Text(pack.label)
                                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                                    .foregroundColor(selected ? .white : LilBeanColors.oledPhosphorWhite)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(selected ? LilBeanColors.warmCoralRose : Color(hex: "23252E"))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(GotchaShader.allCases) { shader in
                            let selected = bt.gotchaShader == shader
                            Button(action: {
                                UISelectionFeedbackGenerator().selectionChanged()
                                bt.setGotchaShader(shader)
                            }) {
                                Text(shader.label)
                                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                                    .foregroundColor(selected ? Color.black : LilBeanColors.oledPhosphorWhite)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 5)
                                    .background(selected ? LilBeanColors.champagneGold : Color(hex: "1D1F27"))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))

            // 09 Gotcha 20-Expression Matrix
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("09 // GOTCHA EXPRESSION MATRIX")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.oledPhosphorMuted)
                    Spacer()
                    if let step = armedStepIdx {
                        Text("ASSIGN → S\(step + 1)")
                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                            .foregroundColor(LilBeanColors.warmCoralRose)
                    }
                }

                LazyVGrid(columns: [GridItem(.adaptive(minimum: 82), spacing: 6)], spacing: 6) {
                    ForEach(bt.gotchaPack.expressions) { expr in
                        let selected = bt.gotchaExpression == expr
                        Button(action: {
                            UISelectionFeedbackGenerator().selectionChanged()
                            if let step = armedStepIdx, step < editingCombo.steps.count {
                                var updated = editingCombo
                                updated.steps[step] = expr
                                if activeComboSlot == 0 { hbCombo = updated } else { grCombo = updated }
                                bt.gotchaExpression = expr
                                armedStepIdx = nil
                            } else {
                                bt.setGotchaExpression(expr, liveOnly: false)
                            }
                        }) {
                            Text(String(format: "%02d %@", expr.rawValue, expr.shortLabel))
                                .font(.system(size: 10, weight: .bold, design: .monospaced))
                                .foregroundColor(selected ? .white : LilBeanColors.oledPhosphorWhite)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 7)
                                .background(selected ? LilBeanColors.warmCoralRose : Color(hex: "23252E"))
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))

            // 10 Combo Sequencer (#3)
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("10 // COMBO SEQUENCER (NVS)")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.warmCoralRose)
                    Spacer()
                    Text("\(Int(editingCombo.stepDuration100ms) * 100)MS")
                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.champagneGold)
                }

                HStack(spacing: 8) {
                    ForEach([(0, "♥ HEARTBEAT"), (1, "✦ GREETING")], id: \.0) { slot, title in
                        let active = activeComboSlot == slot
                        Button(action: {
                            activeComboSlot = slot
                            armedStepIdx = nil
                        }) {
                            Text(title)
                                .font(.system(size: 10, weight: .bold, design: .monospaced))
                                .foregroundColor(active ? .white : LilBeanColors.oledPhosphorMuted)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                                .background(active ? LilBeanColors.warmCoralRose : Color(hex: "1F212A"))
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }

                HStack(spacing: 6) {
                    ForEach(Array(editingCombo.steps.enumerated()), id: \.offset) { idx, stepExpr in
                        let armed = armedStepIdx == idx
                        Button(action: {
                            armedStepIdx = armed ? nil : idx
                            bt.gotchaExpression = stepExpr
                        }) {
                            VStack(spacing: 2) {
                                Text("S\(idx + 1)")
                                    .font(.system(size: 9, design: .monospaced))
                                    .foregroundColor(LilBeanColors.oledPhosphorMuted)
                                Text(stepExpr.shortLabel)
                                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                                    .foregroundColor(LilBeanColors.oledPhosphorWhite)
                                    .lineLimit(1)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(armed ? LilBeanColors.warmCoralRose.opacity(0.25) : Color(hex: "1B1D24"))
                            .cornerRadius(10)
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(armed ? LilBeanColors.warmCoralRose : Color(hex: "3A3E4C"), lineWidth: 1.2)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }

                HStack(spacing: 8) {
                    Button(action: {
                        wifiStudioMode = false
                        bt.setGotchaCombo(editingCombo, previewNow: true, saveToNvs: false)
                        Task {
                            previewPlaying = true
                            let ns = UInt64(editingCombo.stepDuration100ms) * 100_000_000
                            for st in editingCombo.steps {
                                previewExpr = st
                                try? await Task.sleep(nanoseconds: ns)
                            }
                            previewPlaying = false
                        }
                    }) {
                        Text(previewPlaying ? "PLAYING..." : "▶ PREVIEW")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(LilBeanColors.oledPhosphorWhite)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .background(Color(hex: "262934"))
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)

                    Button(action: {
                        armedStepIdx = nil
                        bt.setGotchaCombo(editingCombo, previewNow: true, saveToNvs: true)
                    }) {
                        Text("SAVE COMBO")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .background(LilBeanColors.warmCoralRose)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))

            // 11 Server Tracker IoT (On-Demand Wi-Fi)
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("11 // SERVER TRACKER IOT")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.warmCoralRose)
                    Spacer()
                    Button(action: {
                        srvMonitorOn.toggle()
                        bt.setServerMonitor(enabled: srvMonitorOn)
                    }) {
                        Text(srvMonitorOn ? "LIVE ON" : "WI-FI OFF")
                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                            .foregroundColor(.white)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(srvMonitorOn ? LilBeanColors.signalCoral : Color(hex: "262832"))
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }

                HStack(spacing: 8) {
                    TextField("Wi-Fi SSID", text: $srvSsid)
                        .textFieldStyle(.roundedBorder)
                    SecureField("Password", text: $srvPass)
                        .textFieldStyle(.roundedBorder)
                }
                HStack(spacing: 8) {
                    TextField("Agent IP / Host", text: $srvHost)
                        .textFieldStyle(.roundedBorder)
                    TextField("Port", text: $srvPort)
                        .textFieldStyle(.roundedBorder)
                        .frame(width: 72)
                    Button("SYNC") {
                        bt.syncServerTracker(
                            ssid: srvSsid,
                            pass: srvPass,
                            host: srvHost,
                            port: UInt16(srvPort) ?? 9876
                        )
                    }
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundColor(.white)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(LilBeanColors.warmCoralRose)
                    .clipShape(Capsule())
                    .buttonStyle(.plain)
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))

            // 12 Universal 128x64 1-Bit Video & Photo Player (0x19 BLE Stream)
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text("12 // UNIVERSAL IPS/OLED VIDEO PLAYER")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.warmCoralRose)
                    Spacer()
                    Button(action: { videoInvert.toggle() }) {
                        Text(videoInvert ? "INVERT: ON" : "INVERT: OFF")
                            .font(.system(size: 9, weight: .bold, design: .monospaced))
                            .foregroundColor(videoInvert ? .black : LilBeanColors.oledPhosphorMuted)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(videoInvert ? LilBeanColors.champagneGold : Color(hex: "23252E"))
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach([("LOVE_ME_NOT", "🎵 LOVE ME NOT"), ("BATMAN", "🦇 BATMAN"), ("HEARTWAVE", "♥ HEARTWAVE"), ("STARFIELD", "✦ STARFIELD")], id: \.0) { pid, lbl in
                            let active = videoPlaying && videoClipTitle == pid
                            Button(action: {
                                videoClipTitle = pid
                                videoFrames = ProtocolCodec.generatePresetVideoClip(pid, frameCount: 24)
                                videoFrameIdx = 0
                                videoPlaying = true
                            }) {
                                Text(lbl)
                                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                                    .foregroundColor(active ? .white : LilBeanColors.oledPhosphorWhite)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(active ? LilBeanColors.warmCoralRose : Color(hex: "23252E"))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                HStack(spacing: 8) {
                    PhotosPicker(selection: $selectedPhotoItem, matching: .any(of: [.images])) {
                        Text("PICK MEDIA")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(LilBeanColors.oledPhosphorWhite)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .background(Color(hex: "262934"))
                            .clipShape(Capsule())
                    }
                    .onChange(of: selectedPhotoItem) { newItem in
                        guard let item = newItem else { return }
                        Task {
                            if let data = try? await item.loadTransferable(type: Data.self),
                               let uiImg = UIImage(data: data) {
                                let xbm = ProtocolCodec.ditherImageToXbm(uiImg, invert: videoInvert)
                                videoClipTitle = "CUSTOM 1-BIT"
                                videoFrames = [xbm]
                                videoFrameIdx = 0
                                videoPlaying = true
                            }
                        }
                    }

                    Button(action: {
                        if videoPlaying {
                            videoPlaying = false
                            bt.stopVideoStream()
                        } else if !videoFrames.isEmpty {
                            videoPlaying = true
                        }
                    }) {
                        Text(videoPlaying ? "■ STOP" : "▶ STREAM")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .background(videoPlaying ? LilBeanColors.signalCoral : LilBeanColors.warmCoralRose)
                            .clipShape(Capsule())
                    }
                    .disabled(videoFrames.isEmpty && !videoPlaying)
                    .buttonStyle(.plain)
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(videoPlaying ? LilBeanColors.warmCoralRose : LilBeanColors.deerflowTileBorder, lineWidth: 1))
            .task(id: videoPlaying) {
                while videoPlaying && !videoFrames.isEmpty {
                    let frame = videoFrames[videoFrameIdx % videoFrames.count]
                    bt.streamVideoFrame(frame)
                    try? await Task.sleep(nanoseconds: 90_000_000)
                    videoFrameIdx = (videoFrameIdx + 1) % max(1, videoFrames.count)
                }
            }

            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text("07 // LIVE 1.69\" ST7789V + MAX98357A STUDIO")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.warmCoralRose)
                    Text(wifiStudioMode ? "On-Demand Wi-Fi WS:81 • Home / Hotspot" : "BLE Low-Power Lyric & Visualizer Sync")
                        .font(.system(size: 12))
                        .foregroundColor(LilBeanColors.oledPhosphorWhite)
                }
                Spacer()
                Button(action: {
                    UISelectionFeedbackGenerator().selectionChanged()
                    wifiStudioMode.toggle()
                }) {
                    Text(wifiStudioMode ? "WIFI:81" : "BLE MODE")
                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                        .foregroundColor(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 7)
                        .background(wifiStudioMode ? LilBeanColors.signalCoral : Color(hex: "262832"))
                        .clipShape(Capsule())
                }
            }
            .padding(14)
            .background(LilBeanColors.deerflowTile)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(LilBeanColors.deerflowTileBorder, lineWidth: 1))
        }
    }

    private func tactileButton(title: String, icon: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            action()
        }) {
            HStack(spacing: 8) {
                Text(title)
                    .font(.system(size: 13, weight: .bold, design: .monospaced))
                    .foregroundColor(
                        obsidianSkin
                            ? (enabled ? LilBeanColors.oledPhosphorWhite : LilBeanColors.oledPhosphorMuted.opacity(0.5))
                            : (enabled ? LilBeanColors.stoneInk : LilBeanColors.stoneMuted.opacity(0.5))
                    )
                Text(icon)
                    .font(.system(size: 14))
                    .foregroundColor(enabled ? LilBeanColors.warmCoralRose : .gray)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 13)
            .background(
                LinearGradient(
                    colors: obsidianSkin
                        ? [Color(hex: "2A2D37"), Color(hex: "1A1C22")]
                        : [Color(hex: "F3F0EB"), Color(hex: "CEC8BF")],
                    startPoint: .top,
                    endPoint: .bottom
                )
            )
            .clipShape(Capsule())
            .overlay(
                Capsule().stroke(
                    obsidianSkin ? Color(hex: "3C404E") : Color.white.opacity(0.85),
                    lineWidth: 1.2
                )
            )
            .shadow(color: .black.opacity(enabled ? 0.18 : 0.05), radius: 5, x: 0, y: 3)
        }
        .disabled(!enabled)
        .buttonStyle(.plain)
    }

    private var statusText: String {
        switch bt.connectionState {
        case .authenticated: return "Connected"
        case .connecting: return "Connecting"
        case .connectedUnauthenticated: return "Pairing"
        case .scanning: return "Scanning"
        case .disconnected: return "Standby"
        }
    }

    private var separationAlertBanner: some View {
        HStack(spacing: 10) {
            Text("⚠")
                .foregroundColor(LilBeanColors.signalCoral)
            VStack(alignment: .leading, spacing: 2) {
                Text("LIL BEAN SEPARATED (>20S)")
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundColor(LilBeanColors.oledPhosphorWhite)
                Text("Keychain link lost — check pocket or bag.")
                    .font(.system(size: 11))
                    .foregroundColor(LilBeanColors.oledPhosphorMuted)
            }
            Spacer()
        }
        .padding(12)
        .background(LilBeanColors.deerflowTile)
        .cornerRadius(14)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(LilBeanColors.signalCoral, lineWidth: 1.2))
    }

    private func drawGotchaOledPreview(
        context: inout GraphicsContext,
        size: CGSize,
        expr: GotchaExpression,
        shader: GotchaShader,
        t: TimeInterval
    ) {
        let scale = min(size.width / 128.0, size.height / 64.0)
        let vpW = 128.0 * scale
        let vpH = 64.0 * scale
        let ox = (size.width - vpW) / 2.0
        let oy = (size.height - vpH) / 2.0
        let bg = obsidianSkin ? LilBeanColors.oledObsidian : LilBeanColors.oledEspresso
        let fg = LilBeanColors.oledPhosphorWhite
        let acc = LilBeanColors.warmCoralRose

        let frameRect = CGRect(x: ox, y: oy, width: vpW, height: vpH)
        context.fill(Path(roundedRect: frameRect, cornerRadius: 4 * scale), with: .color(bg))
        context.stroke(Path(roundedRect: frameRect, cornerRadius: 4 * scale), with: .color(fg.opacity(0.22)), lineWidth: scale)

        let cy = 34.0 + sin(t * 2.2) * 1.5
        let lx = 36.0
        let rx = 92.0
        func rbox(_ x: Double, _ y: Double, _ w: Double, _ h: Double, _ r: Double, _ c: Color = fg) {
            let rect = CGRect(x: ox + x * scale, y: oy + y * scale, width: w * scale, height: h * scale)
            context.fill(Path(roundedRect: rect, cornerRadius: r * scale), with: .color(c))
        }
        func disc(_ x: Double, _ y: Double, _ r: Double, _ c: Color = fg) {
            let rect = CGRect(x: ox + (x - r) * scale, y: oy + (y - r) * scale, width: r * 2 * scale, height: r * 2 * scale)
            context.fill(Path(ellipseIn: rect), with: .color(c))
        }

        switch expr {
        case .gotchaZero:
            rbox(lx - 12, cy - 16, 24, 32, 9)
            rbox(rx - 12, cy - 16, 24, 32, 9)
            rbox(58, cy - 2, 12, 4, 1, acc)
            rbox(lx - 5, cy - 9, 10, 18, 4, bg)
            rbox(rx - 5, cy - 9, 10, 18, 4, bg)
        case .cyberShades:
            rbox(lx - 20, cy - 11, 36, 20, 3)
            rbox(rx - 16, cy - 11, 36, 20, 3)
            rbox(lx + 16, cy - 8, rx - lx - 32, 5, 0)
        case .hypnoticRings:
            for r in [16.0, 12.0, 8.0, 4.0] {
                let lRect = CGRect(x: ox + (lx - r) * scale, y: oy + (cy - r) * scale, width: r * 2 * scale, height: r * 2 * scale)
                let rRect = CGRect(x: ox + (rx - r) * scale, y: oy + (cy - r) * scale, width: r * 2 * scale, height: r * 2 * scale)
                context.stroke(Path(ellipseIn: lRect), with: .color(fg), lineWidth: 1.3 * scale)
                context.stroke(Path(ellipseIn: rRect), with: .color(fg), lineWidth: 1.3 * scale)
            }
        case .roboSlits:
            rbox(lx - 16, cy - 8, 32, 16, 3)
            rbox(rx - 16, cy - 8, 32, 16, 3)
            rbox(lx - 11, cy - 2, 22, 4, 0, bg)
            rbox(rx - 11, cy - 2, 22, 4, 0, bg)
            rbox(lx - 3, cy - 2, 6, 4, 0, acc)
            rbox(rx - 3, cy - 2, 6, 4, 0, acc)
        case .minimalDots:
            rbox(lx - 4, cy - 5, 8, 10, 3)
            rbox(rx - 4, cy - 5, 8, 10, 3)
        case .sleepy, .blink:
            rbox(lx - 15, cy - 2, 30, 5, 2)
            rbox(rx - 15, cy - 2, 30, 5, 2)
        default:
            disc(lx + 1, cy, 14)
            disc(rx - 1, cy, 14)
            disc(lx - 2, cy - 4, 4, bg)
            disc(rx - 5, cy - 4, 4, bg)
            rbox(lx - 18, cy + 13, 7, 2, 1, acc)
            rbox(rx + 11, cy + 13, 7, 2, 1, acc)
        }

        let eff = shader == .autoEco ? GotchaShader.scanline : shader
        if eff == .scanline || eff == .dotMatrix {
            for y in stride(from: 2.0, to: 64.0, by: 3.0) {
                var p = Path()
                p.move(to: CGPoint(x: ox, y: oy + y * scale))
                p.addLine(to: CGPoint(x: ox + vpW, y: oy + y * scale))
                context.stroke(p, with: .color(bg), lineWidth: scale)
            }
        }
        if eff == .dotMatrix {
            for x in stride(from: 2.0, to: 128.0, by: 3.0) {
                var p = Path()
                p.move(to: CGPoint(x: ox + x * scale, y: oy))
                p.addLine(to: CGPoint(x: ox + x * scale, y: oy + vpH))
                context.stroke(p, with: .color(bg), lineWidth: scale)
            }
        }
    }

    private func drawXbmOledPreview(context: inout GraphicsContext, size: CGSize, xbm: Data) {
        let scale = min(size.width / 128.0, size.height / 64.0)
        let vpW = 128.0 * scale
        let vpH = 64.0 * scale
        let ox = (size.width - vpW) / 2.0
        let oy = (size.height - vpH) / 2.0
        let bg = obsidianSkin ? LilBeanColors.oledObsidian : LilBeanColors.oledEspresso
        let fg = LilBeanColors.oledPhosphorWhite

        let frameRect = CGRect(x: ox, y: oy, width: vpW, height: vpH)
        context.fill(Path(roundedRect: frameRect, cornerRadius: 4 * scale), with: .color(bg))
        context.stroke(Path(roundedRect: frameRect, cornerRadius: 4 * scale), with: .color(LilBeanColors.warmCoralRose.opacity(0.35)), lineWidth: scale)

        guard xbm.count >= 1024 else { return }
        let bytes = [UInt8](xbm)
        for y in 0..<64 {
            let rowOff = y * 16
            let py = oy + Double(y) * scale
            for bx in 0..<16 {
                let bv = bytes[rowOff + bx]
                if bv != 0 {
                    let baseX = bx << 3
                    for bit in 0..<8 where ((bv >> bit) & 1) != 0 {
                        let rect = CGRect(x: ox + Double(baseX + bit) * scale, y: py, width: scale * 0.96, height: scale * 0.96)
                        context.fill(Path(rect), with: .color(fg))
                    }
                }
            }
        }
    }
}

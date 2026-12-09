import SwiftUI

@main
struct LilBeanApp: App {
    @StateObject private var bt = LilBeanBluetoothManager.shared
    @StateObject private var beacon = BeaconRangingManager.shared
    @State private var showBootSplash = true

    var body: some Scene {
        WindowGroup {
            ZStack {
                HomeView()

                if showBootSplash {
                    PixelBootSplashOverlay {
                        withAnimation(.easeOut(duration: 0.28)) {
                            showBootSplash = false
                        }
                    }
                    .transition(.opacity)
                    .zIndex(10)
                }
            }
            .preferredColorScheme(.dark)
            .tint(LilBeanColors.warmCoralRose)
            .alert("Lil Bean", isPresented: Binding(
                get: { bt.commandMessage != nil },
                set: { if !$0 { bt.commandMessage = nil } }
            )) {
                Button("OK") { bt.commandMessage = nil }
            } message: {
                Text(bt.commandMessage ?? "")
            }
        }
    }
}

struct PixelBootSplashOverlay: View {
    var onFinished: () -> Void
    @State private var bootProgress: CGFloat = 0.0

    private static let grid: [String] = [
        "......................RR.RR...",
        "............MMM......RRRRRRR..",
        "...........M...M.....RGRRRRR..",
        "............MWM.......RRRRR...",
        ".......................RRR....",
        ".......WWWWWWWWWWWWW....R.....",
        ".....WWBBBBBBBBBBBBBWW........",
        "...WWBBHHHHHBBBBBBBBBBWW......",
        "..WBBHHHBBBBBBBBBBBBBBBBW.....",
        ".WBBHHBBBBBBBBBBBBBBBBBBBW....",
        ".WBBHBBBBBBBBBBBBBBBBBBBBW....",
        "WBBBBBBBBBBBBBBBBBBBBBBBBBW...",
        "WBBBB.WWW.BBBBBBB.WWW.BBBBW...",
        "WBBB.WWGGW.BBBBB.WWGGW.BBBW...",
        "WBBB.WWWWW.BBBBB.WWWWW.BBBW...",
        "WBBB.WWWWW.BBBBB.WWWWW.BBBW...",
        "WBBBB.WWW.BBBBBBB.WWW.BBBBW...",
        "WBBBBBBBBBBBBBBBBBBBBBBBBBW...",
        "WBBBSRRBBBBWBBBWBBBBRRSBBBW...",
        "WBBBRRRRBBBBWWWBBBBRRRRBBBW...",
        ".WBBSRRBBBBBBBBBBBBBRRSBBW....",
        ".WBBBBBBBBBBBBBBBBBBBBBBBW....",
        "..WBBBBBBBBBBBBBBBBBBBBBW.....",
        "...WWBBBBBBBBBBBBBBBBBWW......",
        ".....WWBBBBBBBBBBBBBWW........",
        ".......WWWWWWWWWWWWW.........."
    ]

    var body: some View {
        ZStack {
            LilBeanColors.oledEspresso.ignoresSafeArea()

            VStack(spacing: 22) {
                Canvas { context, size in
                    let cols: CGFloat = 30
                    let rows = CGFloat(Self.grid.count)
                    let cell = min(size.width / cols, size.height / rows)
                    let block = cell * 0.83
                    let originX = (size.width / 2.0) - (13.5 * cell)
                    let originY = (size.height - rows * cell) / 2.0

                    for (gy, line) in Self.grid.enumerated() {
                        for (gx, ch) in line.enumerated() where ch != "." {
                            let color: Color
                            switch ch {
                            case "W": color = Color(hex: "F2ECE6")
                            case "G": color = .white
                            case "M": color = Color(hex: "A89D96")
                            case "B": color = Color(hex: "2D2421")
                            case "H": color = Color(hex: "4C3E39")
                            case "R": color = LilBeanColors.warmCoralRose
                            case "S": color = Color(hex: "A63B48")
                            default:  color = .clear
                            }
                            let rect = CGRect(
                                x: originX + CGFloat(gx) * cell,
                                y: originY + CGFloat(gy) * cell,
                                width: block,
                                height: block
                            )
                            context.fill(Path(roundedRect: rect, cornerRadius: cell * 0.14), with: .color(color))
                        }
                    }
                }
                .frame(width: 196, height: 170)

                // 10-Segment Pixel Boot Progress Bar
                HStack(spacing: 4) {
                    let lit = max(1, Int((bootProgress * 10.0).rounded()))
                    ForEach(0..<10, id: \.self) { idx in
                        Rectangle()
                            .fill(idx < lit ? LilBeanColors.warmCoralRose : Color(hex: "352D2A"))
                            .frame(width: 14, height: 10)
                    }
                }
                .padding(4)
                .border(Color(hex: "4A403C"), width: 1.5)

                VStack(spacing: 4) {
                    Text("LIL BEAN // LB-01")
                        .font(.system(size: 17, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.oledPhosphorWhite)
                    Text("● FOR TATAI WITH LOVE ♥")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.warmCoralRose)
                }
            }
        }
        .onAppear {
            withAnimation(.linear(duration: 1.75)) {
                bootProgress = 1.0
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.9) {
                onFinished()
            }
        }
    }
}

import SwiftUI
import UIKit

struct MoteLabsView: View {
    @State private var pitchPx: Int = 8
    @State private var mirrorX: Bool = true
    @State private var selectedTab: Int = 0
    @State private var dots: [Bool] = Array(repeating: false, count: 30 * 35)

    private let moteOrange = Color(red: 1.0, green: 0.353, blue: 0.122)
    private let moteObsidian = Color(red: 0.043, green: 0.043, blue: 0.051)
    private let moteOat = Color(red: 0.957, green: 0.937, blue: 0.902)

    var body: some View {
        let dims = MotePackCodec.gridDimensions(pitchPx: pitchPx)
        VStack(spacing: 12) {
            Text("MOTE LABS · MT-01")
                .font(.headline)
                .foregroundColor(moteOat)

            Picker("Tab", selection: $selectedTab) {
                Text("Design").tag(0)
                Text("Draw").tag(1)
                Text("Dope Sheet").tag(2)
                Text("Rituals").tag(3)
            }
            .pickerStyle(.segmented)

            GeometryReader { geo in
                Canvas { context, size in
                    let cellW = size.width / CGFloat(dims.cols)
                    let cellH = size.height / CGFloat(dims.rows)
                    let radius = min(cellW, cellH) * 0.37
                    for gy in 0..<dims.rows {
                        for gx in 0..<dims.cols {
                            let idx = gy * dims.cols + gx
                            guard idx < dots.count, dots[idx] else { continue }
                            let cx = CGFloat(gx) * cellW + cellW / 2
                            let cy = CGFloat(gy) * cellH + cellH / 2
                            let logX = CGFloat(gx * pitchPx) + CGFloat(pitchPx) / 2
                            let logY = CGFloat(gy * pitchPx) + CGFloat(pitchPx) / 2
                            let isAccent = logX > 148 && logY < 95
                            let rect = CGRect(x: cx - radius, y: cy - radius, width: radius * 2, height: radius * 2)
                            context.fill(Path(ellipseIn: rect), with: .color(isAccent ? moteOrange : moteOat))
                        }
                    }
                }
                .background(moteObsidian)
                .clipShape(RoundedRectangle(cornerRadius: MotePackCodec.cornerRadiusPx))
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onEnded { value in
                            let gx = min(max(Int((value.location.x / geo.size.width) * CGFloat(dims.cols)), 0), dims.cols - 1)
                            let gy = min(max(Int((value.location.y / geo.size.height) * CGFloat(dims.rows)), 0), dims.rows - 1)
                            let idx = gy * dims.cols + gx
                            if idx < dots.count {
                                let next = !dots[idx]
                                dots[idx] = next
                                if mirrorX {
                                    let mx = dims.cols - 1 - gx
                                    dots[gy * dims.cols + mx] = next
                                }
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            }
                        }
                )
            }
            .aspectRatio(240.0 / 280.0, contentMode: .fit)

            HStack {
                Toggle("Mirror X", isOn: $mirrorX)
                    .foregroundColor(moteOat)
                Button("Sync to MOTE") {
                    let packed = MotePackCodec.packMsbFirst(grid: dots, cols: dims.cols, rows: dims.rows)
                    _ = MotePackCodec.crc32(packed)
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                }
                .buttonStyle(.borderedProminent)
                .tint(moteOrange)
            }
        }
        .padding()
        .background(moteObsidian.ignoresSafeArea())
    }
}

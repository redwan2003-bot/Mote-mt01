import SwiftUI

struct PulseRadarView: View {
    let proximity: ProximityBand
    let rssi: Int

    @State private var ripple = false

    var body: some View {
        ZStack {
            // Concentric Animated Ripple Rings
            Circle()
                .stroke(ringColor.opacity(0.2), lineWidth: 2)
                .frame(width: 220, height: 220)
                .scaleEffect(ripple ? 1.15 : 0.95)

            Circle()
                .stroke(ringColor.opacity(0.4), lineWidth: 2.5)
                .frame(width: 160, height: 160)
                .scaleEffect(ripple ? 1.08 : 0.98)

            Circle()
                .stroke(ringColor.opacity(0.7), lineWidth: 3)
                .frame(width: 100, height: 100)

            // Center Pin
            Circle()
                .fill(ringColor)
                .frame(width: 28, height: 28)
                .overlay(
                    Image(systemName: "antenna.radiowaves.left.and.right")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(.white)
                )
                .shadow(color: ringColor.opacity(0.4), radius: 6, x: 0, y: 3)
        }
        .frame(height: 240)
        .onAppear {
            withAnimation(.easeInOut(duration: 1.5).repeatForever(autoreverses: true)) {
                ripple = true
            }
        }
    }

    private var ringColor: Color {
        switch proximity {
        case .immediate:
            return LilBeanColors.sageDark
        case .near:
            return LilBeanColors.peachAccent
        case .far:
            return Color(hex: "F8B4B4")
        case .unknown:
            return LilBeanColors.cocoaLight.opacity(0.4)
        }
    }
}

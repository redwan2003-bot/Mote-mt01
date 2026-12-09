import SwiftUI

struct BatteryStatusGauge: View {
    let batteryState: ProtocolConstants.BatteryState
    let batteryMv: UInt16
    let percentage: Int

    var body: some View {
        HStack(spacing: 8) {
            // Icon
            ZStack {
                RoundedRectangle(cornerRadius: 4)
                    .stroke(batteryColor, lineWidth: 1.8)
                    .frame(width: 24, height: 13)

                // Fill level
                if percentage >= 0 {
                    HStack {
                        RoundedRectangle(cornerRadius: 2)
                            .fill(batteryColor)
                            .frame(width: max(2, CGFloat(percentage) * 0.18), height: 9)
                        Spacer(minLength: 0)
                    }
                    .padding(.leading, 2)
                    .frame(width: 24)
                }

                // Battery nipple
                Capsule()
                    .fill(batteryColor)
                    .frame(width: 2, height: 5)
                    .offset(x: 13)
            }

            // Text
            if percentage >= 0 {
                Text("\(percentage)%")
                    .font(.system(.subheadline, design: .rounded, weight: .bold))
                    .foregroundColor(LilBeanColors.cocoaText)

                Text("(\(batteryMv) mV)")
                    .font(.system(.caption, design: .rounded))
                    .foregroundColor(LilBeanColors.cocoaLight)
            } else {
                Text("Unknown")
                    .font(.system(.subheadline, design: .rounded, weight: .medium))
                    .foregroundColor(LilBeanColors.cocoaLight)
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 5)
        .background(batteryColor.opacity(0.12))
        .cornerRadius(12)
    }

    private var batteryColor: Color {
        switch batteryState {
        case .normal:
            return percentage > 20 ? LilBeanColors.sageDark : LilBeanColors.peachAccent
        case .low:
            return Color.red.opacity(0.85)
        case .unknown:
            return LilBeanColors.cocoaLight
        }
    }
}

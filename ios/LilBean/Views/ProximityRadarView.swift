import SwiftUI

struct ProximityRadarView: View {
    @ObservedObject var bt = LilBeanBluetoothManager.shared
    @ObservedObject var beacon = BeaconRangingManager.shared

    var body: some View {
        NavigationView {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 24) {
                    Text("Apple iBeacon & CoreLocation Radar")
                        .font(.system(.subheadline, design: .rounded))
                        .foregroundColor(LilBeanColors.cocoaLight)
                        .padding(.top, 4)

                    // Concentric Animated Radar
                    PulseRadarView(proximity: beacon.proximity, rssi: beacon.rssi)
                        .padding(.vertical, 10)

                    // Proximity Status Card
                    VStack(spacing: 8) {
                        Text(beacon.proximity.title)
                            .font(.system(.title2, design: .rounded, weight: .bold))
                            .foregroundColor(LilBeanColors.cocoaText)

                        Text(beacon.proximity.subtitle)
                            .font(.system(.body, design: .rounded))
                            .foregroundColor(LilBeanColors.cocoaLight)

                        if beacon.accuracyMeters >= 0 {
                            Text("Estimated distance: ~\(String(format: "%.1f", beacon.accuracyMeters)) meters")
                                .font(.system(.caption, design: .rounded, weight: .semibold))
                                .foregroundColor(LilBeanColors.sageDark)
                                .padding(.top, 4)
                        }
                    }
                    .padding(20)
                    .frame(maxWidth: .infinity)
                    .background(LilBeanColors.cardBg)
                    .cornerRadius(24)
                    .overlay(
                        RoundedRectangle(cornerRadius: 24)
                            .stroke(LilBeanColors.cardBorder, lineWidth: 1.5)
                    )
                    .padding(.horizontal)

                    // Proximity Zones Legend
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Proximity Zones")
                            .font(.system(.subheadline, design: .rounded, weight: .bold))
                            .foregroundColor(LilBeanColors.cocoaText)

                        zoneRow(color: LilBeanColors.sageDark, title: "Immediate (< 0.5m)", desc: "Right next to you or in your pocket")
                        zoneRow(color: LilBeanColors.peachAccent, title: "Near (0.5m – 3m)", desc: "Somewhere in the room with you")
                        zoneRow(color: Color(hex: "F8B4B4"), title: "Far (> 3m)", desc: "Down the hall or out of sight")
                    }
                    .padding(18)
                    .frame(maxWidth: .infinity)
                    .background(LilBeanColors.cardBg)
                    .cornerRadius(20)
                    .overlay(
                        RoundedRectangle(cornerRadius: 20)
                            .stroke(LilBeanColors.cardBorder, lineWidth: 1.5)
                    )
                    .padding(.horizontal)

                    Spacer(minLength: 30)
                }
            }
            .background(LilBeanColors.creamBg.ignoresSafeArea())
            .navigationTitle("Radar")
        }
    }

    private func zoneRow(color: Color, title: String, desc: String) -> some View {
        HStack(spacing: 12) {
            Circle()
                .fill(color)
                .frame(width: 12, height: 12)

            VStack(alignment: .leading, spacing: 1) {
                Text(title)
                    .font(.system(.caption, design: .rounded, weight: .bold))
                    .foregroundColor(LilBeanColors.cocoaText)
                Text(desc)
                    .font(.system(.caption2, design: .rounded))
                    .foregroundColor(LilBeanColors.cocoaLight)
            }
        }
    }
}

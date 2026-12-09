import WidgetKit
import SwiftUI

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> LilBeanWidgetEntry {
        LilBeanWidgetEntry(
            date: Date(),
            mood: .love,
            isConnected: true,
            batteryPercentage: 87,
            loveNotePreview: "FAVORITE HUMAN <3"
        )
    }

    func getSnapshot(in context: Context, completion: @escaping (LilBeanWidgetEntry) -> Void) {
        let note = UserDefaults.standard.string(forKey: "last_love_note_preview") ?? "FAVORITE HUMAN <3"
        let entry = LilBeanWidgetEntry(
            date: Date(),
            mood: .love,
            isConnected: true,
            batteryPercentage: 87,
            loveNotePreview: note
        )
        completion(entry)
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let note = UserDefaults.standard.string(forKey: "last_love_note_preview") ?? "FAVORITE HUMAN <3"
        let entry = LilBeanWidgetEntry(
            date: Date(),
            mood: .love,
            isConnected: true,
            batteryPercentage: 87,
            loveNotePreview: note
        )
        let nextUpdate = Calendar.current.date(byAdding: .minute, value: 15, to: Date())!
        let timeline = Timeline(entries: [entry], policy: .after(nextUpdate))
        completion(timeline)
    }
}

struct LilBeanWidgetEntry: TimelineEntry {
    let date: Date
    let mood: Mood
    let isConnected: Bool
    let batteryPercentage: Int
    let loveNotePreview: String
}

struct LilBeanWidgetEntryView: View {
    @Environment(\.widgetFamily) var family
    var entry: Provider.Entry

    var body: some View {
        switch family {
        case .systemSmall:
            // Option 04 — 2x2 DeerFlow Dot-Matrix Ring Widget
            ZStack {
                LilBeanColors.deerflowTile
                VStack(spacing: 8) {
                    ZStack {
                        Circle()
                            .stroke(Color.white.opacity(0.14), style: StrokeStyle(lineWidth: 5, dash: [3, 4]))
                            .frame(width: 68, height: 68)
                        Circle()
                            .trim(from: 0, to: CGFloat(max(0, min(100, entry.batteryPercentage))) / 100.0)
                            .stroke(LilBeanColors.warmCoralRose, style: StrokeStyle(lineWidth: 5, lineCap: .round, dash: [3, 4]))
                            .rotationEffect(.degrees(-90))
                            .frame(width: 68, height: 68)
                        Text("♥")
                            .font(.system(size: 24))
                            .foregroundColor(LilBeanColors.warmCoralRose)
                    }
                    Text(entry.isConnected ? "\(entry.batteryPercentage)% • IN POCKET" : "STANDBY")
                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                        .foregroundColor(LilBeanColors.oledPhosphorWhite)
                        .lineLimit(1)
                }
                .padding(10)
            }

        default:
            // Option 04 — 4x2 Split-Chassis Tactile Home Screen Widget
            ZStack {
                LilBeanColors.ceramicStone
                HStack(spacing: 8) {
                    // Left Recessed Dot-Matrix OLED Readout
                    VStack(alignment: .leading, spacing: 5) {
                        HStack(spacing: 5) {
                            Circle()
                                .fill(entry.isConnected ? LilBeanColors.warmCoralRose : LilBeanColors.oledPhosphorMuted)
                                .frame(width: 6, height: 6)
                            Text("LB-01 // TATAI")
                                .font(.system(size: 10, weight: .bold, design: .monospaced))
                                .foregroundColor(LilBeanColors.warmCoralRose)
                        }
                        Text(entry.isConnected ? "CONNECTED • \(entry.batteryPercentage)%" : "OUT OF RANGE")
                            .font(.system(size: 12, weight: .bold, design: .monospaced))
                            .foregroundColor(LilBeanColors.oledPhosphorWhite)
                        Text("\"\(entry.loveNotePreview)\"")
                            .font(.system(size: 10, design: .monospaced))
                            .foregroundColor(LilBeanColors.oledPhosphorMuted)
                            .lineLimit(2)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                    .background(LilBeanColors.oledEspresso)
                    .cornerRadius(16)

                    // Right Stacked Flush Tactile Piano Keys
                    VStack(spacing: 6) {
                        pianoPill(title: "HEART ♥")
                        pianoPill(title: "PING 🔔")
                    }
                    .frame(width: 88)
                }
                .padding(8)
            }
        }
    }

    private func pianoPill(title: String) -> some View {
        VStack(spacing: 4) {
            Text(title)
                .font(.system(size: 11, weight: .bold, design: .monospaced))
                .foregroundColor(LilBeanColors.stoneInk)
            Capsule()
                .fill(LilBeanColors.warmCoralRose)
                .frame(width: 20, height: 3)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(
            LinearGradient(
                colors: [Color(hex: "F2EFEA"), Color(hex: "D6CFC6")],
                startPoint: .top,
                endPoint: .bottom
            )
        )
        .cornerRadius(12)
    }
}

struct LilBeanWidget: Widget {
    let kind: String = "LilBeanWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: Provider()) { entry in
            LilBeanWidgetEntryView(entry: entry)
        }
        .configurationDisplayName("Lil Bean Tactile")
        .description("Split-Chassis & DeerFlow Dot-Matrix Ring widgets for Tatai's Lil Bean.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

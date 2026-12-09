import SwiftUI

struct MoodPickerView: View {
    @ObservedObject var bt = LilBeanBluetoothManager.shared

    let columns = [
        GridItem(.flexible(), spacing: 14),
        GridItem(.flexible(), spacing: 14)
    ]

    var body: some View {
        NavigationView {
            ScrollView(showsIndicators: false) {
                VStack(spacing: 16) {
                    // Header Subtitle
                    Text("Tap an expression to change Lil Bean's physical face instantly!")
                        .font(.system(.subheadline, design: .rounded))
                        .foregroundColor(LilBeanColors.cocoaLight)
                        .padding(.horizontal)
                        .padding(.top, 4)

                    // 9 Moods Grid
                    LazyVGrid(columns: columns, spacing: 14) {
                        ForEach(Mood.allCases) { mood in
                            moodCard(for: mood)
                        }
                    }
                    .padding(.horizontal)

                    Spacer(minLength: 30)
                }
            }
            .background(LilBeanColors.creamBg.ignoresSafeArea())
            .navigationTitle("Expressions")
        }
    }

    private func moodCard(for mood: Mood) -> some View {
        let isSelected = bt.currentMood == mood

        return Button(action: {
            let impact = UIImpactFeedbackGenerator(style: .medium)
            impact.impactOccurred()
            bt.setMood(mood)
        }) {
            VStack(spacing: 10) {
                // Mini Face
                LilBeanMascotFaceView(mood: mood, size: 85)
                    .padding(.top, 8)

                Text(mood.displayName)
                    .font(.system(.headline, design: .rounded, weight: .bold))
                    .foregroundColor(LilBeanColors.cocoaText)

                Text(mood.emoji)
                    .font(.system(.caption, design: .monospaced, weight: .bold))
                    .foregroundColor(LilBeanColors.cocoaLight)
                    .padding(.bottom, 6)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 10)
            .background(isSelected ? mood.themeColor.opacity(0.35) : LilBeanColors.cardBg)
            .cornerRadius(20)
            .overlay(
                RoundedRectangle(cornerRadius: 20)
                    .stroke(isSelected ? mood.themeColor : LilBeanColors.cardBorder, lineWidth: isSelected ? 2.5 : 1.5)
            )
            .shadow(color: isSelected ? mood.themeColor.opacity(0.3) : Color.clear, radius: 8, x: 0, y: 4)
        }
        .disabled(bt.connectionState != .authenticated)
        .buttonStyle(ScaleButtonStyle())
    }
}

struct ScaleButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.94 : 1.0)
            .animation(.easeInOut(duration: 0.15), value: configuration.isPressed)
    }
}

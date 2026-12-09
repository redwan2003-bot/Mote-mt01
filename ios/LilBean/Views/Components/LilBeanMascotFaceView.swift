import SwiftUI

struct LilBeanMascotFaceView: View {
    let mood: Mood
    var size: CGFloat = 160

    @State private var isBlinking = false
    @State private var isWinking = false
    @State private var heartOffset: CGFloat = 0
    @State private var zOffset: CGFloat = 0
    @State private var blushScale: CGFloat = 1.0

    private let timer = Timer.publish(every: 3.5, on: .main, in: .common).autoconnect()

    var body: some View {
        ZStack {
            // Bean Body Shape
            RoundedRectangle(cornerRadius: size * 0.42, style: .continuous)
                .fill(LilBeanColors.creamBg)
                .overlay(
                    RoundedRectangle(cornerRadius: size * 0.42, style: .continuous)
                        .stroke(LilBeanColors.cocoaText, lineWidth: 4)
                )
                .shadow(color: LilBeanColors.cocoaText.opacity(0.08), radius: 12, x: 0, y: 6)

            // Dynamic Pookie Cheeks (Blush)
            HStack(spacing: size * 0.52) {
                Circle()
                    .fill(LilBeanColors.babyRose.opacity(mood == .happy || mood == .love ? 0.85 : 0.4))
                    .frame(width: size * 0.17, height: size * 0.17)
                    .scaleEffect(blushScale)
                Circle()
                    .fill(LilBeanColors.babyRose.opacity(mood == .happy || mood == .love ? 0.85 : 0.4))
                    .frame(width: size * 0.17, height: size * 0.17)
                    .scaleEffect(blushScale)
            }
            .offset(y: size * 0.10)

            // Eyes & Expression
            HStack(spacing: size * 0.32) {
                // Left Eye
                eyeShape(isLeft: true)
                // Right Eye
                eyeShape(isLeft: false)
            }
            .offset(y: -size * 0.04)

            // Mouth
            mouthShape()
                .offset(y: size * 0.12)

            // Floating Floating Badges (Hearts for Love, ZZZ for Sleepy)
            if mood == .love {
                Image(systemName: "heart.fill")
                    .foregroundColor(LilBeanColors.babyRose)
                    .font(.system(size: size * 0.18))
                    .offset(x: sin(heartOffset * 0.1) * 8, y: -size * 0.42 + heartOffset)
            } else if mood == .sleepy {
                Text("z Z Z")
                    .font(.system(size: size * 0.12, weight: .bold, design: .rounded))
                    .foregroundColor(LilBeanColors.cocoaLight.opacity(0.8))
                    .offset(x: size * 0.35 + zOffset * 0.5, y: -size * 0.35 + zOffset)
            }
        }
        .frame(width: size, height: size * 0.95)
        .onReceive(timer) { _ in
            triggerBlinkPhysics()
        }
        .onAppear {
            startMoodLoop()
        }
        .onChange(of: mood) { _ in
            startMoodLoop()
        }
    }

    @ViewBuilder
    private func eyeShape(isLeft: Bool) -> some View {
        let isClosed = isBlinking || (isWinking && isLeft)

        switch mood {
        case .normal, .happy:
            if isClosed {
                Capsule()
                    .fill(LilBeanColors.cocoaText)
                    .frame(width: size * 0.16, height: 4)
            } else {
                Circle()
                    .fill(LilBeanColors.cocoaText)
                    .frame(width: size * 0.15, height: size * 0.15)
            }
        case .surprised:
            Circle()
                .stroke(LilBeanColors.cocoaText, lineWidth: 4)
                .frame(width: size * 0.20, height: size * 0.20)
        case .sleepy:
            Capsule()
                .fill(LilBeanColors.cocoaText)
                .frame(width: size * 0.15, height: 3.5)
        case .angry:
            Capsule()
                .fill(LilBeanColors.cocoaText)
                .frame(width: size * 0.15, height: 4)
                .rotationEffect(.degrees(isLeft ? 20 : -20))
        case .sad:
            Capsule()
                .fill(LilBeanColors.cocoaText)
                .frame(width: size * 0.15, height: 4)
                .rotationEffect(.degrees(isLeft ? -15 : 15))
        case .excited, .love:
            if isClosed {
                Capsule()
                    .fill(LilBeanColors.cocoaText)
                    .frame(width: size * 0.16, height: 4)
            } else {
                Image(systemName: mood == .love ? "heart.fill" : "star.fill")
                    .foregroundColor(mood == .love ? LilBeanColors.roseLove : LilBeanColors.peachAccent)
                    .font(.system(size: size * 0.16))
            }
        case .suspicious:
            Capsule()
                .fill(LilBeanColors.cocoaText)
                .frame(width: size * 0.14, height: 3)
                .offset(y: isLeft ? -2 : 2)
        }
    }

    @ViewBuilder
    private func mouthShape() -> some View {
        switch mood {
        case .happy, .excited, .love:
            Circle()
                .trim(from: 0.1, to: 0.9)
                .stroke(LilBeanColors.cocoaText, style: StrokeStyle(lineWidth: 3.5, lineCap: .round))
                .frame(width: size * 0.18, height: size * 0.14)
        case .surprised:
            Circle()
                .stroke(LilBeanColors.cocoaText, lineWidth: 3.5)
                .frame(width: size * 0.10, height: size * 0.10)
        case .sleepy, .normal:
            Capsule()
                .fill(LilBeanColors.cocoaText)
                .frame(width: size * 0.12, height: 3)
        case .angry:
            Capsule()
                .fill(LilBeanColors.cocoaText)
                .frame(width: size * 0.14, height: 3)
        case .sad:
            Circle()
                .trim(from: 0.6, to: 1.4)
                .stroke(LilBeanColors.cocoaText, style: StrokeStyle(lineWidth: 3.5, lineCap: .round))
                .frame(width: size * 0.16, height: size * 0.12)
        case .suspicious:
            Capsule()
                .fill(LilBeanColors.cocoaText)
                .frame(width: size * 0.10, height: 3)
                .rotationEffect(.degrees(10))
        }
    }

    private func triggerBlinkPhysics() {
        let isWinkRoll = Int.random(in: 1...4) == 1
        withAnimation(.easeIn(duration: 0.12)) {
            if isWinkRoll && (mood == .normal || mood == .happy || mood == .love) {
                isWinking = true
            } else {
                isBlinking = true
            }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
            withAnimation(.easeOut(duration: 0.12)) {
                self.isBlinking = false
                self.isWinking = false
            }
        }
    }

    private func startMoodLoop() {
        if mood == .love {
            withAnimation(.easeInOut(duration: 1.8).repeatForever(autoreverses: true)) {
                heartOffset = -8
            }
        } else if mood == .sleepy {
            withAnimation(.easeInOut(duration: 2.2).repeatForever(autoreverses: true)) {
                zOffset = -10
            }
        } else if mood == .happy {
            withAnimation(.easeInOut(duration: 1.2).repeatForever(autoreverses: true)) {
                blushScale = 1.25
            }
        } else {
            heartOffset = 0
            zOffset = 0
            blushScale = 1.0
        }
    }
}

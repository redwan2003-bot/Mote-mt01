import Foundation
import SwiftUI

enum Mood: UInt8, CaseIterable, Identifiable {
    case normal     = 0
    case happy      = 1
    case surprised  = 2
    case sleepy     = 3
    case angry      = 4
    case sad        = 5
    case excited    = 6
    case love       = 7
    case suspicious = 8

    var id: UInt8 { rawValue }

    var displayName: String {
        switch self {
        case .normal:     return "Normal"
        case .happy:      return "Happy"
        case .surprised:  return "Surprised"
        case .sleepy:     return "Sleepy"
        case .angry:      return "Angry"
        case .sad:        return "Sad"
        case .excited:    return "Excited"
        case .love:       return "Love"
        case .suspicious: return "Suspicious"
        }
    }

    var emoji: String {
        switch self {
        case .normal:     return "(=^･ω･^=)"
        case .happy:      return "( ˆᴗˆ )"
        case .surprised:  return "( O.O )"
        case .sleepy:     return "(-.-)zZ"
        case .angry:      return "( >_< )"
        case .sad:        return "( ;_; )"
        case .excited:    return "(*^o^*)"
        case .love:       return "(♥ω♥*)"
        case .suspicious: return "(¬_¬)"
        }
    }

    var tagline: String {
        switch self {
        case .normal:     return "Just chilling and watching the world go by"
        case .happy:      return "Wiggling with joy and rosy glowing cheeks!"
        case .surprised:  return "Whoa! Eyes wide and full of wonder!"
        case .sleepy:     return "Drowsy little bean drifting 'z Z Z' bubbles"
        case .angry:      return "A fierce little sprout, handle with care!"
        case .sad:        return "Needs a warm hug and head pats right now"
        case .excited:    return "Bouncing with endless beans energy!"
        case .love:       return "Floating heart badges and sparkling love!"
        case .suspicious: return "Narrow eyes watching what you're doing..."
        }
    }

    var themeColor: Color {
        switch self {
        case .normal:     return LilBeanColors.sagePrimary
        case .happy:      return LilBeanColors.peachAccent
        case .surprised:  return Color(hex: "FDE68A")
        case .sleepy:     return Color(hex: "BFDBFE")
        case .angry:      return Color(hex: "FECACA")
        case .sad:        return Color(hex: "E2E8F0")
        case .excited:    return LilBeanColors.peachAccent
        case .love:       return LilBeanColors.roseLove
        case .suspicious: return Color(hex: "DDD6FE")
        }
    }
}

enum GotchaExpression: UInt8, CaseIterable, Identifiable {
    case sleepy          = 0
    case awake           = 1
    case blink           = 2
    case happy           = 3
    case wink            = 4
    case gotchaZero      = 5
    case wingedMecha     = 6
    case starEyes        = 7
    case sparklePupil    = 8
    case hypnoticRings   = 9
    case boredLids       = 10
    case cyberShades     = 11
    case smugSmirk       = 12
    case mechaTriangles  = 13
    case capsuleSlant    = 14
    case flameCrown      = 15
    case cryingMelt      = 16
    case skepticalBrow   = 17
    case roboSlits       = 18
    case minimalDots     = 19

    var id: UInt8 { rawValue }

    var shortLabel: String {
        switch self {
        case .sleepy:         return "SLEEPY"
        case .awake:          return "AWAKE"
        case .blink:          return "BLINK"
        case .happy:          return "HAPPY"
        case .wink:           return "WINK"
        case .gotchaZero:     return "GOTCHA"
        case .wingedMecha:    return "MECHA"
        case .starEyes:       return "STAR"
        case .sparklePupil:   return "SPARKLE"
        case .hypnoticRings:  return "HYPNO"
        case .boredLids:      return "BORED"
        case .cyberShades:    return "SHADES"
        case .smugSmirk:      return "SMIRK"
        case .mechaTriangles: return "WEDGE"
        case .capsuleSlant:   return "SLANT"
        case .flameCrown:     return "FLAME"
        case .cryingMelt:     return "MELT"
        case .skepticalBrow:  return "BROW"
        case .roboSlits:      return "SLITS"
        case .minimalDots:    return "DOTS"
        }
    }
}

enum GotchaShader: UInt8, CaseIterable, Identifiable {
    case none      = 0
    case scanline  = 1
    case dotMatrix = 2
    case autoEco   = 3

    var id: UInt8 { rawValue }

    var label: String {
        switch self {
        case .none:      return "SOLID"
        case .scanline:  return "SCANLINE"
        case .dotMatrix: return "DOT-MATRIX"
        case .autoEco:   return "AUTO-ECO"
        }
    }
}

enum GotchaPack: UInt8, CaseIterable, Identifiable {
    case all    = 0
    case pookie = 1
    case cyber  = 2
    case meme   = 3

    var id: UInt8 { rawValue }

    var label: String {
        switch self {
        case .all:    return "ALL (20)"
        case .pookie: return "POOKIE"
        case .cyber:  return "CYBER"
        case .meme:   return "MEME"
        }
    }

    var expressions: [GotchaExpression] {
        switch self {
        case .all:
            return GotchaExpression.allCases
        case .pookie:
            return [.awake, .happy, .wink, .starEyes, .sparklePupil, .sleepy]
        case .cyber:
            return [.gotchaZero, .wingedMecha, .cyberShades, .mechaTriangles, .roboSlits, .hypnoticRings]
        case .meme:
            return [.smugSmirk, .boredLids, .skepticalBrow, .cryingMelt, .flameCrown, .minimalDots]
        }
    }
}

struct GotchaComboConfig: Equatable {
    var slot: UInt8 // 0 = Heartbeat, 1 = Greeting
    var steps: [GotchaExpression]
    var stepDuration100ms: UInt8 = 6
    var shaderOverride: UInt8 = 0xFF

    static let defaultHeartbeat = GotchaComboConfig(
        slot: 0,
        steps: [.wink, .starEyes, .flameCrown, .happy],
        stepDuration100ms: 6,
        shaderOverride: 0xFF
    )

    static let defaultGreeting = GotchaComboConfig(
        slot: 1,
        steps: [.awake, .sparklePupil, .happy],
        stepDuration100ms: 5,
        shaderOverride: 0xFF
    )
}

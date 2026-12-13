import SwiftUI

enum LilBeanColors {
    // Tactile Split-Chassis x Warm Coral DeerFlow Palette
    static let oledEspresso       = Color(hex: "211B19")
    static let oledObsidian       = Color(hex: "0C0D10")
    static let oledPhosphorWhite  = Color(hex: "F5F0EB")
    static let oledPhosphorMuted  = Color(hex: "A89D96")

    // Romantic & Technical Dot-Matrix Accents
    static let warmCoralRose      = Color(hex: "FF5A1F")
    static let emeraldLed         = Color(hex: "10B981")
    static let signalCoral        = Color(hex: "FF4D2D")
    static let champagneGold      = Color(hex: "E5C8A8")

    // Dual Hardware Chassis Finishes (Option 03)
    static let ceramicStone       = Color(hex: "E3DFD9")
    static let ceramicStoneDark   = Color(hex: "CFC9C0")
    static let ceramicStoneBorder = Color(hex: "B5ADA4")
    static let stoneInk           = Color(hex: "2D2623")
    static let stoneMuted         = Color(hex: "695E58")

    static let matteObsidian      = Color(hex: "17181C")
    static let matteObsidianLight = Color(hex: "25272E")
    static let matteObsidianBorder = Color(hex: "333640")

    // DeerFlow Inset Bento Tiles
    static let deerflowTile       = Color(hex: "131417")
    static let deerflowTileBorder = Color(hex: "282A30")

    // Legacy compatibility aliases across existing Swift files
    static let creamBg            = ceramicStone
    static let creamCard          = deerflowTile
    static let cocoaText          = oledPhosphorWhite
    static let cocoaLight         = oledPhosphorMuted
    static let cocoaMuted         = oledPhosphorMuted
    static let strawberryMilk     = Color(hex: "FDE2E4")
    static let babyRose           = warmCoralRose
    static let coralPeach         = signalCoral
    static let matchaPuff         = warmCoralRose
    static let matchaDark         = warmCoralRose
    static let sagePrimary        = warmCoralRose
    static let sageDark           = warmCoralRose
    static let peachAccent        = signalCoral
    static let roseLove           = warmCoralRose
    static let fairyLilac         = Color(hex: "E8DFF5")
    static let honeyButter        = Color(hex: "FCF6BD")
    static let cardBg             = deerflowTile
    static let cardBorder         = deerflowTileBorder
    static let squircleShadow     = Color.black.opacity(0.25)
}

extension Color {
    init(hex: String) {
        let hex = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        var int: UInt64 = 0
        Scanner(string: hex).scanHexInt64(&int)
        let a, r, g, b: UInt64
        switch hex.count {
        case 3:
            (a, r, g, b) = (255, (int >> 8) * 17, (int >> 4 & 0xF) * 17, (int & 0xF) * 17)
        case 6:
            (a, r, g, b) = (255, int >> 16, int >> 8 & 0xFF, int & 0xFF)
        case 8:
            (a, r, g, b) = (int >> 24, int >> 16 & 0xFF, int >> 8 & 0xFF, int & 0xFF)
        default:
            (a, r, g, b) = (255, 0, 0, 0)
        }

        self.init(
            .sRGB,
            red: Double(r) / 255,
            green: Double(g) / 255,
            blue: Double(b) / 255,
            opacity: Double(a) / 255
        )
    }
}

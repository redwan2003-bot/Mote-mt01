import Foundation

struct DeviceInfo: Identifiable, Equatable {
    var id: String { "\(hardwareId)-\(fwVersionCode)" }
    let protocolVersion: UInt16
    let hardwareId: UInt16
    let fwVersionCode: UInt32
    let fwVersionStr: String
    let hwModelStr: String
    let maxOtaSlotSize: UInt32
    let isOwnerBonded: Bool
    let isPairingWindowOpen: Bool
    let isBatDividerPopulated: Bool
    let isRollbackEnabled: Bool
}

struct DeviceStatus: Equatable {
    let protocolVersion: UInt8
    let batteryState: ProtocolConstants.BatteryState
    let linkAuthState: ProtocolConstants.LinkAuthState
    let deviceMode: ProtocolConstants.DeviceMode
    let batteryMv: UInt16
    let activeOtaSlot: UInt8
    let pendingVerify: Bool
    let uptimeSec: UInt32
    let ownerTag: Data
    var activeExpr: GotchaExpression = .gotchaZero
    var activeShader: GotchaShader = .none
    var activePack: GotchaPack = .all

    var batteryPercentage: Int {
        if batteryState == .unknown || batteryMv == 0 { return -1 }
        // Calibrated 1S LiPo lookup curve (14 calibration points)
        let lut: [(mv: Int, pct: Int)] = [
            (4200, 100),
            (4150, 95),
            (4100, 90),
            (4030, 80),
            (3950, 70),
            (3880, 60),
            (3830, 50),
            (3780, 40),
            (3740, 30),
            (3700, 20),
            (3650, 12),
            (3550, 5),
            (3500, 1),
            (3400, 0)
        ]
        let mv = Int(batteryMv)
        if mv >= lut.first!.mv { return 100 }
        if mv <= lut.last!.mv { return 0 }
        for i in 0..<(lut.count - 1) {
            let high = lut[i]
            let low = lut[i + 1]
            if mv >= low.mv {
                let pct = low.pct + ((mv - low.mv) * (high.pct - low.pct)) / (high.mv - low.mv)
                return max(0, min(100, pct))
            }
        }
        return 0
    }
}

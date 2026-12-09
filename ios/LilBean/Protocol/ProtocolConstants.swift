import Foundation
import CoreBluetooth

enum ProtocolConstants {
    // 128-bit Proprietary GATT Service & Characteristics
    static let serviceUUID        = CBUUID(string: "7a1b0001-4c69-6c42-6561-6e5f76310000")
    static let charDeviceInfoUUID = CBUUID(string: "7a1b0002-4c69-6c42-6561-6e5f76310000")
    static let charStatusUUID     = CBUUID(string: "7a1b0003-4c69-6c42-6561-6e5f76310000")
    static let charOwnerCtrlUUID  = CBUUID(string: "7a1b0004-4c69-6c42-6561-6e5f76310000")
    static let charOtaCtrlUUID    = CBUUID(string: "7a1b0005-4c69-6c42-6561-6e5f76310000")
    static let charOtaDataUUID    = CBUUID(string: "7a1b0006-4c69-6c42-6561-6e5f76310000")
    static let charOtaAckUUID     = CBUUID(string: "7a1b0007-4c69-6c42-6561-6e5f76310000")

    // Apple iBeacon Proximity UUID (matches GATT service UUID for unified identity)
    static let beaconProximityUUID = UUID(uuidString: "7a1b0001-4c69-6c42-6561-6e5f76310000")!
    static let beaconMajor: UInt16 = 1

    // Protocol Version & Hardware
    static let protocolVersion: UInt8 = 1
    static let hardwareIdLilBeanV1: UInt16 = 0x4C42 // "LB"

    // Owner Control Opcodes
    static let ownerOpHeartbeatAck: UInt8        = 0x01
    static let ownerOpSetMood: UInt8             = 0x02
    static let ownerOpUnpairOwner: UInt8         = 0x03
    static let ownerOpPingFind: UInt8            = 0x05
    static let ownerOpSetFinderPhone: UInt8      = 0x06
    static let ownerOpHeartbeatSend: UInt8       = 0x07
    static let ownerOpHeartbeatReturn: UInt8     = 0x08
    static let ownerOpSetLoveNote: UInt8         = 0x09
    static let ownerOpSetDecisionItems: UInt8    = 0x0B
    static let ownerOpTriggerNightlight: UInt8   = 0x0D
    static let ownerOpSetFeatureFlags: UInt8     = 0x0F
    static let ownerOpSetShader: UInt8           = 0x13
    static let ownerOpSetPack: UInt8             = 0x14
    static let ownerOpSetCombo: UInt8            = 0x15
    static let ownerOpSetWifiCreds: UInt8        = 0x16
    static let ownerOpSetServerTarget: UInt8     = 0x17
    static let ownerOpSetServerMonitor: UInt8    = 0x18
    static let ownerOpVideoFrame: UInt8          = 0x19
    static let ownerOpEmergencySos: UInt8        = 0x1E

    // Video Frame Flags (0x19)
    static let videoFrameBytes: Int              = 1024
    static let videoFlagRle: UInt8               = 0x01
    static let videoFlagCommit: UInt8            = 0x02
    static let videoFlagClear: UInt8             = 0x04
    static let videoFlagNoAck: UInt8             = 0x08

    // Packet Sizes
    static let ownerHeartbeatSize: Int = 11
    static let ownerSetMoodSize: Int = 2
    static let ownerSetShaderSize: Int = 3
    static let ownerSetPackSize: Int = 2
    static let ownerSetComboSize: Int = 10
    static let ownerSetFinderPhoneSize: Int = 21
    static let ownerSetLoveNoteSize: Int = 50
    static let ownerSetDecisionSize: Int = 130
    static let ownerNightlightSize: Int = 2
    static let deviceInfoSize: Int = 48
    static let statusPayloadSize: Int = 20
    static let statusPayloadV2Size: Int = 22
    enum BatteryState: UInt8 {
        case unknown = 0
        case normal  = 1
        case low     = 2
    }

    enum LinkAuthState: UInt8 {
        case disconnected       = 0
        case authenticatedOwner = 1
        case connectedUnauth    = 2
    }

    enum DeviceMode: UInt8 {
        case onboarding     = 0
        case normalPet      = 1
        case finderLost     = 2
        case lowBatAlert    = 3
        case otaConfirmWait = 4
        case otaReceiving   = 5
        case otaVerifying   = 6
        case otaRebooting   = 7
    }

}

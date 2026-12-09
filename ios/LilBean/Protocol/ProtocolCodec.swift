import Foundation
import UIKit

enum ProtocolCodec {
    // MARK: - Encoders

    static func encodeHeartbeatAck(unixEpochSec: Int64, tzOffsetMin: Int16) -> Data {
        var data = Data(capacity: ProtocolConstants.ownerHeartbeatSize)
        var op = ProtocolConstants.ownerOpHeartbeatAck
        var epoch = unixEpochSec.littleEndian
        var tz = tzOffsetMin.littleEndian
        data.append(&op, count: 1)
        data.append(Data(bytes: &epoch, count: MemoryLayout<Int64>.size))
        data.append(Data(bytes: &tz, count: MemoryLayout<Int16>.size))
        return data
    }

    static func encodeSetMood(moodId: UInt8) -> Data {
        var data = Data(capacity: ProtocolConstants.ownerSetMoodSize)
        var op = ProtocolConstants.ownerOpSetMood
        var mood = moodId
        data.append(&op, count: 1)
        data.append(&mood, count: 1)
        return data
    }

    static func encodeSetGotchaExpression(_ expr: GotchaExpression, liveOnly: Bool = false) -> Data {
        if liveOnly {
            return Data([ProtocolConstants.ownerOpSetMood, expr.rawValue, 0x01])
        } else {
            return Data([ProtocolConstants.ownerOpSetMood, expr.rawValue])
        }
    }

    static func encodeSetShader(_ shader: GotchaShader, liveOnly: Bool = false) -> Data {
        Data([ProtocolConstants.ownerOpSetShader, shader.rawValue, liveOnly ? 0x01 : 0x00])
    }

    static func encodeSetPack(_ pack: GotchaPack) -> Data {
        Data([ProtocolConstants.ownerOpSetPack, pack.rawValue])
    }

    static func encodeSetCombo(_ combo: GotchaComboConfig, previewNow: Bool, saveToNvs: Bool) -> Data {
        var out = [UInt8](repeating: 0, count: ProtocolConstants.ownerSetComboSize)
        out[0] = ProtocolConstants.ownerOpSetCombo
        out[1] = min(1, combo.slot)
        let steps = Array(combo.steps.prefix(4))
        out[2] = UInt8(max(2, min(4, steps.count)))
        for i in 0..<4 {
            let expr = i < steps.count ? steps[i] : (steps.last ?? .happy)
            out[3 + i] = expr.rawValue
        }
        out[7] = max(3, min(15, combo.stepDuration100ms))
        out[8] = combo.shaderOverride
        var flags: UInt8 = 0
        if previewNow { flags |= 0x01 }
        if saveToNvs  { flags |= 0x02 }
        out[9] = flags
        return Data(out)
    }

    static func encodeSetServerMonitor(enable: Bool) -> Data {
        Data([ProtocolConstants.ownerOpSetServerMonitor, enable ? 1 : 0])
    }

    static func encodeSetWifiCreds(ssid: String, pass: String) -> Data {
        var data = Data(count: 65)
        data[0] = ProtocolConstants.ownerOpSetWifiCreds
        let sData = utf8Prefix(ssid, maxBytes: 31)
        let pData = utf8Prefix(pass, maxBytes: 31)
        data.replaceSubrange(1..<(1 + sData.count), with: sData)
        data.replaceSubrange(33..<(33 + pData.count), with: pData)
        return data
    }

    static func encodeSetServerTarget(slot: UInt8, host: String, port: UInt16, token: String) -> Data {
        var data = Data(count: 84)
        data[0] = ProtocolConstants.ownerOpSetServerTarget
        data[1] = min(3, slot)
        data[2] = UInt8(port & 0xFF)
        data[3] = UInt8((port >> 8) & 0xFF)
        let hData = utf8Prefix(host, maxBytes: 47)
        let tData = utf8Prefix(token, maxBytes: 31)
        data.replaceSubrange(4..<(4 + hData.count), with: hData)
        data.replaceSubrange(52..<(52 + tData.count), with: tData)
        return data
    }

    static func encodeVideoClearStream(noAck: Bool = false) -> Data {
        var flags = ProtocolConstants.videoFlagClear
        if noAck { flags |= ProtocolConstants.videoFlagNoAck }
        return Data([ProtocolConstants.ownerOpVideoFrame, flags, 0, 0])
    }

    static func encodeVideoFrameChunks(_ xbm1024: Data, maxPayloadBytes: Int = 220, noAck: Bool = true) -> [Data] {
        guard xbm1024.count == ProtocolConstants.videoFrameBytes else { return [] }
        let safeMax = max(32, min(480, (maxPayloadBytes / 2) * 2))
        let bytes = [UInt8](xbm1024)
        var rlePairs: [(UInt8, UInt8)] = []
        var idx = 0
        while idx < bytes.count {
            let b = bytes[idx]
            var run = 1
            while idx + run < bytes.count && bytes[idx + run] == b && run < 255 {
                run += 1
            }
            rlePairs.append((UInt8(run), b))
            idx += run
        }

        var chunks: [Data] = []
        if rlePairs.count * 2 < 960 {
            let maxPairs = safeMax / 2
            var pairIdx = 0
            var dstOffset = 0
            while pairIdx < rlePairs.count {
                let endPair = min(rlePairs.count, pairIdx + maxPairs)
                let isLast = (endPair == rlePairs.count)
                var flags = ProtocolConstants.videoFlagRle
                if isLast { flags |= ProtocolConstants.videoFlagCommit }
                if noAck  { flags |= ProtocolConstants.videoFlagNoAck }
                var pkt = [UInt8]()
                pkt.reserveCapacity(4 + (endPair - pairIdx) * 2)
                pkt.append(ProtocolConstants.ownerOpVideoFrame)
                pkt.append(flags)
                pkt.append(UInt8(dstOffset & 0xFF))
                pkt.append(UInt8((dstOffset >> 8) & 0xFF))
                var covered = 0
                for p in pairIdx..<endPair {
                    pkt.append(rlePairs[p].0)
                    pkt.append(rlePairs[p].1)
                    covered += Int(rlePairs[p].0)
                }
                chunks.append(Data(pkt))
                dstOffset += covered
                pairIdx = endPair
            }
        } else {
            var offset = 0
            while offset < bytes.count {
                let len = min(safeMax, bytes.count - offset)
                let isLast = (offset + len == bytes.count)
                var flags: UInt8 = 0
                if isLast { flags |= ProtocolConstants.videoFlagCommit }
                if noAck  { flags |= ProtocolConstants.videoFlagNoAck }
                var pkt = [UInt8]()
                pkt.reserveCapacity(4 + len)
                pkt.append(ProtocolConstants.ownerOpVideoFrame)
                pkt.append(flags)
                pkt.append(UInt8(offset & 0xFF))
                pkt.append(UInt8((offset >> 8) & 0xFF))
                pkt.append(contentsOf: bytes[offset..<(offset + len)])
                chunks.append(Data(pkt))
                offset += len
            }
        }
        return chunks
    }

    static func ditherImageToXbm(_ image: UIImage, invert: Bool = false) -> Data {
        let w = 128
        let h = 64
        var rgba = [UInt8](repeating: 0, count: w * h * 4)
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        if let ctx = CGContext(
            data: &rgba,
            width: w,
            height: h,
            bitsPerComponent: 8,
            bytesPerRow: w * 4,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ), let cg = image.cgImage {
            ctx.setFillColor(UIColor.black.cgColor)
            ctx.fill(CGRect(x: 0, y: 0, width: w, height: h))
            let scale = min(CGFloat(w) / CGFloat(max(1, cg.width)), CGFloat(h) / CGFloat(max(1, cg.height)))
            let dw = CGFloat(cg.width) * scale
            let dh = CGFloat(cg.height) * scale
            ctx.draw(cg, in: CGRect(x: (CGFloat(w) - dw) / 2.0, y: (CGFloat(h) - dh) / 2.0, width: dw, height: dh))
        }

        var work = [Int](repeating: 0, count: w * h)
        for i in 0..<(w * h) {
            let r = Int(rgba[i * 4])
            let g = Int(rgba[i * 4 + 1])
            let b = Int(rgba[i * 4 + 2])
            let luma = (r * 77 + g * 150 + b * 29) >> 8
            work[i] = invert ? (255 - luma) : luma
        }

        func addErr(_ x: Int, _ y: Int, _ delta: Int) {
            if x >= 0 && x < w && y >= 0 && y < h {
                work[y * w + x] = max(0, min(255, work[y * w + x] + delta))
            }
        }

        var xbm = [UInt8](repeating: 0, count: 1024)
        for y in 0..<h {
            for x in 0..<w {
                let idx = y * w + x
                let oldVal = work[idx]
                let on = oldVal >= 120
                if on {
                    xbm[y * 16 + (x >> 3)] |= UInt8(1 << (x & 7))
                }
                let err8 = (oldVal - (on ? 255 : 0)) / 8
                if err8 != 0 {
                    addErr(x + 1, y, err8)
                    addErr(x + 2, y, err8)
                    addErr(x - 1, y + 1, err8)
                    addErr(x, y + 1, err8)
                    addErr(x + 1, y + 1, err8)
                    addErr(x, y + 2, err8)
                }
            }
        }
        return Data(xbm)
    }

    static func generatePresetVideoClip(_ presetId: String, frameCount: Int = 24) -> [Data] {
        (0..<frameCount).map { f in
            let t = Double(f) / Double(frameCount) * 2.0 * .pi
            var xbm = [UInt8](repeating: 0, count: 1024)
            func setPx(_ x: Int, _ y: Int) {
                if x >= 0 && x < 128 && y >= 0 && y < 64 {
                    xbm[y * 16 + (x >> 3)] |= UInt8(1 << (x & 7))
                }
            }
            if presetId == "BATMAN" {
                let cx = 64.0 + sin(t) * 10.0
                let cy = 32.0 + cos(t * 2.0) * 4.0
                for y in 0..<64 {
                    for x in 0..<128 {
                        let nx = (Double(x) - cx) / 44.0
                        let ny = (Double(y) - cy) / 21.0
                        let dOval = nx * nx + ny * ny
                        if dOval <= 1.0 {
                            let bx = abs(nx)
                            let wing = ny > -0.45 && ny < 0.45 && bx < 0.82
                            let up = (bx > 0.22 && ny < -0.25 + (bx - 0.22) * 0.55)
                            let lo1 = (bx >= 0.12 && bx <= 0.42 && ny > 0.38 - abs(bx - 0.27) * 1.4)
                            let lo2 = (bx > 0.42 && bx <= 0.78 && ny > 0.30 - abs(bx - 0.60) * 1.1)
                            let head = (bx < 0.14 && ny >= -0.58 && ny <= 0.25 && !(bx < 0.06 && ny < -0.38))
                            let inBat = (wing && !up && !lo1 && !lo2) || head
                            if !inBat { setPx(x, y) }
                        }
                    }
                }
            } else if presetId == "LOVE_ME_NOT" {
                for x in 3..<125 { setPx(x, 3); setPx(x, 60) }
                for y in 3..<61  { setPx(3, y); setPx(124, y) }
                let petalsLeft = 6 - min(5, max(0, (f * 6) / frameCount))
                let cx = 34.0, cy = 32.0
                for y in 12...52 {
                    for x in 14...54 {
                        let dx = Double(x) - cx
                        let dy = Double(y) - cy
                        let r = hypot(dx, dy)
                        if r <= 5.5 {
                            setPx(x, y)
                        } else if r >= 6.5 && r <= 17.5 {
                            let ang = Int(((atan2(dy, dx) + .pi) / (2.0 * .pi)) * 6.0) % 6
                            if ang < petalsLeft {
                                let pc = (Double(ang) + 0.5) * (2.0 * .pi / 6.0) - .pi
                                if hypot(Double(x) - (cx + cos(pc) * 11.5), Double(y) - (cy + sin(pc) * 11.5)) <= 5.2 {
                                    setPx(x, y)
                                }
                            }
                        }
                    }
                }
                for (hcx, hcy) in [(84.0, 26.0 + sin(t) * 3.0), (106.0, 37.0 - sin(t) * 3.0)] {
                    for y in 10...54 {
                        for x in 66...120 {
                            let nx = (Double(x) - hcx) / 9.5
                            let ny = -(Double(y) - hcy) / 9.0
                            let eq = nx * nx + ny * ny - 1.0
                            if eq * eq * eq - nx * nx * ny * ny * ny <= 0.0 { setPx(x, y) }
                        }
                    }
                }
            } else if presetId == "STARFIELD" {
                for s in 0..<42 {
                    let ang = Double(s) * 2.39996
                    let spd = 0.4 + Double(s % 5) * 0.18
                    let prog = ((Double(f) / Double(frameCount)) * spd + Double(s) * 0.07).truncatingRemainder(dividingBy: 1.0)
                    let r = 2.0 + prog * prog * 68.0
                    setPx(Int(64.0 + cos(ang) * r), Int(32.0 + sin(ang) * r * 0.55))
                }
            } else { // "HEARTWAVE"
                let sc = 0.85 + sin(t) * 0.18
                for y in 0..<64 {
                    for x in 0..<128 {
                        let nx = (Double(x) - 64.0) / (22.0 * sc)
                        let ny = -(Double(y) - 35.0) / (20.0 * sc)
                        let eq = nx * nx + ny * ny - 1.0
                        if eq * eq * eq - nx * nx * ny * ny * ny <= 0.0 {
                            setPx(x, y)
                        }
                    }
                }
            }
            return Data(xbm)
        }
    }

    static func encodePingFind() -> Data {
        var op = ProtocolConstants.ownerOpPingFind
        return Data(bytes: &op, count: 1)
    }

    static func encodeUnpairOwner() -> Data {
        var op = ProtocolConstants.ownerOpUnpairOwner
        return Data(bytes: &op, count: 1)
    }

    static func encodeSetFinderPhone(phone: String) -> Data {
        var data = Data(capacity: ProtocolConstants.ownerSetFinderPhoneSize)
        var op = ProtocolConstants.ownerOpSetFinderPhone
        data.append(&op, count: 1)

        let asciiBytes = utf8Prefix(phone, maxBytes: 19)
        data.append(asciiBytes)

        let padding = 20 - asciiBytes.count
        if padding > 0 {
            data.append(contentsOf: [UInt8](repeating: 0, count: padding))
        }
        return data
    }

    static func encodeHeartbeatSend() -> Data {
        var op = ProtocolConstants.ownerOpHeartbeatSend
        return Data(bytes: &op, count: 1)
    }

    static func encodeSetLoveNote(index: Int, text: String) -> Data {
        var data = Data(count: ProtocolConstants.ownerSetLoveNoteSize)
        data[0] = ProtocolConstants.ownerOpSetLoveNote
        data[1] = UInt8(index & 0xFF)
        do {
            let textData = utf8Prefix(text, maxBytes: 47)
            data.replaceSubrange(2..<(2 + textData.count), with: textData)
        }
        return data
    }

    static func encodeSetDecision(choices: [String]) -> Data {
        var data = Data(count: ProtocolConstants.ownerSetDecisionSize)
        data[0] = ProtocolConstants.ownerOpSetDecisionItems
        let count = min(8, choices.count)
        data[1] = UInt8(count)
        for i in 0..<count {
            do {
                let choiceData = utf8Prefix(choices[i], maxBytes: 15)
                let start = 2 + (i * 16)
                data.replaceSubrange(start..<(start + choiceData.count), with: choiceData)
            }
        }
        return data
    }

    static func encodeNightlight(enabled: Bool) -> Data {
        var data = Data(capacity: ProtocolConstants.ownerNightlightSize)
        var op = ProtocolConstants.ownerOpTriggerNightlight
        var val: UInt8 = enabled ? 1 : 0
        data.append(&op, count: 1)
        data.append(&val, count: 1)
        return data
    }

    // MARK: - Decoders

    static func decodeDeviceInfo(data: Data) -> DeviceInfo? {
        guard data.count >= ProtocolConstants.deviceInfoSize else { return nil }

        let protocolVersion = UInt16(data[0]) | (UInt16(data[1]) << 8)
        let hardwareId = UInt16(data[2]) | (UInt16(data[3]) << 8)
        let fwVersionCode = UInt32(data[4]) | (UInt32(data[5]) << 8) | (UInt32(data[6]) << 16) | (UInt32(data[7]) << 24)

        let fwVersionStr = extractCString(from: data, offset: 8, maxLen: 16)
        let hwModelStr = extractCString(from: data, offset: 24, maxLen: 16)
        let maxOtaSlotSize = UInt32(data[40]) | (UInt32(data[41]) << 8) | (UInt32(data[42]) << 16) | (UInt32(data[43]) << 24)
        let flags = data[44]

        return DeviceInfo(
            protocolVersion: protocolVersion,
            hardwareId: hardwareId,
            fwVersionCode: fwVersionCode,
            fwVersionStr: fwVersionStr,
            hwModelStr: hwModelStr,
            maxOtaSlotSize: maxOtaSlotSize,
            isOwnerBonded: (flags & 0x01) != 0,
            isPairingWindowOpen: (flags & 0x02) != 0,
            isBatDividerPopulated: (flags & 0x04) != 0,
            isRollbackEnabled: (flags & 0x08) != 0
        )
    }

    static func decodeStatus(data: Data) -> DeviceStatus? {
        guard data.count >= ProtocolConstants.statusPayloadSize else { return nil }

        let protocolVersion = data[0]
        let batteryStateRaw = data[1]
        let linkAuthStateRaw = data[2]
        let deviceModeRaw = data[3]
        let batteryMv = UInt16(data[4]) | (UInt16(data[5]) << 8)
        let activeOtaSlot = data[6]
        let pendingVerify = data[7]
        let uptimeSec = UInt32(data[8]) | (UInt32(data[9]) << 8) | (UInt32(data[10]) << 16) | (UInt32(data[11]) << 24)
        let ownerTag = data.subdata(in: 12..<20)

        var activeExpr: GotchaExpression = .gotchaZero
        var activeShader: GotchaShader = .none
        var activePack: GotchaPack = .all
        if data.count >= ProtocolConstants.statusPayloadV2Size {
            activeExpr = GotchaExpression(rawValue: data[20]) ?? .gotchaZero
            let packed = data[21]
            activePack = GotchaPack(rawValue: (packed >> 4) & 0x0F) ?? .all
            activeShader = GotchaShader(rawValue: packed & 0x0F) ?? .none
        }

        return DeviceStatus(
            protocolVersion: protocolVersion,
            batteryState: ProtocolConstants.BatteryState(rawValue: batteryStateRaw) ?? .unknown,
            linkAuthState: ProtocolConstants.LinkAuthState(rawValue: linkAuthStateRaw) ?? .disconnected,
            deviceMode: ProtocolConstants.DeviceMode(rawValue: deviceModeRaw) ?? .normalPet,
            batteryMv: batteryMv,
            activeOtaSlot: activeOtaSlot,
            pendingVerify: pendingVerify != 0,
            uptimeSec: uptimeSec,
            ownerTag: ownerTag,
            activeExpr: activeExpr,
            activeShader: activeShader,
            activePack: activePack
        )
    }

    private static func utf8Prefix(_ text: String, maxBytes: Int) -> Data {
        var result = Data()
        for scalar in text.unicodeScalars {
            let bytes = Data(String(scalar).utf8)
            if result.count + bytes.count > maxBytes { break }
            result.append(bytes)
        }
        return result
    }

    private static func extractCString(from data: Data, offset: Int, maxLen: Int) -> String {
        guard offset + maxLen <= data.count else { return "" }
        let sub = data.subdata(in: offset..<(offset + maxLen))
        if let nullIdx = sub.firstIndex(of: 0) {
            let valid = sub.subdata(in: 0..<nullIdx)
            return String(data: valid, encoding: .utf8) ?? ""
        }
        return String(data: sub, encoding: .utf8) ?? ""
    }
}

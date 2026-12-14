import Foundation

enum MotePackCodec {
    static let displayW = 240
    static let displayH = 280
    static let cornerRadiusPx: CGFloat = 39
    static let maxBleChunkBytes = 512

    static func gridDimensions(pitchPx: Int) -> (cols: Int, rows: Int, rowBytes: Int) {
        let cols = displayW / pitchPx
        let rows = displayH / pitchPx
        let rowBytes = (cols + 7) / 8
        return (cols, rows, rowBytes)
    }

    static func packMsbFirst(grid: [Bool], cols: Int, rows: Int) -> Data {
        let rowBytes = (cols + 7) / 8
        var out = Data(repeating: 0, count: rows * rowBytes)
        for gy in 0..<rows {
            for gx in 0..<cols {
                if grid[gy * cols + gx] {
                    let idx = gy * rowBytes + (gx >> 3)
                    out[idx] |= UInt8(0x80 >> (gx & 7))
                }
            }
        }
        return out
    }

    static func unpackMsbFirst(data: Data, cols: Int, rows: Int) -> [Bool] {
        let rowBytes = (cols + 7) / 8
        var out = Array(repeating: false, count: cols * rows)
        for gy in 0..<rows {
            for gx in 0..<cols {
                let idx = gy * rowBytes + (gx >> 3)
                if idx < data.count {
                    out[gy * cols + gx] = (data[idx] & UInt8(0x80 >> (gx & 7))) != 0
                }
            }
        }
        return out
    }

    static func crc32(_ data: Data) -> UInt32 {
        var crc: UInt32 = 0xFFFF_FFFF
        for byte in data {
            crc ^= UInt32(byte)
            for _ in 0..<8 {
                crc = (crc >> 1) ^ ((crc & 1) != 0 ? 0xEDB8_8320 : 0)
            }
        }
        return crc ^ 0xFFFF_FFFF
    }

    static func chunkForBle(_ data: Data, mtuPayload: Int = maxBleChunkBytes) -> [Data] {
        let step = min(max(mtuPayload, 20), maxBleChunkBytes)
        var chunks: [Data] = []
        var offset = 0
        while offset < data.count {
            let end = min(offset + step, data.count)
            chunks.append(data.subdata(in: offset..<end))
            offset = end
        }
        return chunks
    }
}

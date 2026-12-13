package com.s5spp.tester.protocol

import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Unofficial Trimble S5 Bluetooth Classic SPP protocol definitions & parser,
 * implemented strictly from S5_protocol_spec.md (excluding unconfirmed/low items).
 */
object S5Protocol {

    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    // Safety limits specified in Chapter 5
    const val MAX_SLEW_SPEED = 250_000
    const val DEFAULT_SLEW_SPEED = 150_000
    const val MIN_SLEW_DURATION_MS = 50L
    const val MAX_SLEW_DURATION_MS = 1_500L
    const val DEFAULT_SLEW_DURATION_MS = 300L

    // Keepalive interval specified in Chapter 1.3 & Chapter 4
    const val KEEPALIVE_INTERVAL_MS = 2_500L

    // Angle spike threshold specified in Chapter 2
    const val ANGLE_JUMP_DISCARD_THRESHOLD = 40_000_000L

    // Distance validity bounds specified in Chapter 2
    const val MIN_VALID_DISTANCE_RAW = 1L
    const val MAX_VALID_DISTANCE_RAW = 2_000_000L
    const val MAX_VALID_AUX_EXCLUSIVE = 1_000L

    const val FRAME_DELIMITER: Byte = 0xC0.toByte()
    const val STATUS_FRAME_LENGTH = 64

    val STATUS_HEADER = byteArrayOf(
        0x02, 0x45, 0x00, 0x02, 0x01, 0x64
    )

    val KEEPALIVE_FRAME = byteArrayOf(0xFF.toByte(), 0xC0.toByte())

    // Chapter 3: Stop (CMD 5B)
    val STOP_COMMAND = byteArrayOf(
        0x13, 0x07, 0x00, 0x01, 0x02, 0x5B, 0x40, 0xC0.toByte()
    )

    // Chapter 3: Measure (CMD 69, arg 02)
    val MEASURE_COMMAND = byteArrayOf(
        0x13, 0x08, 0x00, 0x01, 0x02, 0x69, 0x40, 0x02, 0xC0.toByte()
    )

    // Chapter 4 Step 2: Handshake frames (3 frames)
    val HANDSHAKE_FRAMES: List<ByteArray> = listOf(
        hexToBytes("FF C0 0B 0C 00 00 00 09 00 39 30 00 00 00 C0"),
        hexToBytes("0B 0C 00 00 02 01 02 39 30 00 00 00 C0"),
        hexToBytes("0B 0C 00 00 02 0B 02 39 30 00 00 00 C0")
    )

    data class InitCommand(
        val label: String,
        val expectedCmd: Int,
        val frame: ByteArray
    )

    // Chapter 4 Step 3: Initialization sequence (14 frames, exact bytes)
    val INIT_COMMANDS: List<InitCommand> = listOf(
        InitCommand("A0", 0xA0, hexToBytes("13 09 00 01 02 A0 40 64 00 C0")),
        InitCommand("A1", 0xA1, hexToBytes("13 0B 00 01 02 A1 40 EF 3D 76 09 C0")),
        InitCommand("5B", 0x5B, hexToBytes("13 07 00 01 02 5B 40 C0")),
        InitCommand("AB", 0xAB, hexToBytes("13 07 00 01 02 AB 40 C0")),
        InitCommand("A2", 0xA2, hexToBytes("13 07 00 01 02 A2 40 C0")),
        InitCommand("BF", 0xBF, hexToBytes("13 0B 00 01 02 BF 40 EA 07 0C 08 C0")),
        InitCommand("E4", 0xE4, hexToBytes("13 08 00 01 02 E4 40 02 C0")),
        InitCommand("AD", 0xAD, hexToBytes("13 07 00 01 02 AD 40 C0")),
        InitCommand("68", 0x68, hexToBytes("13 08 00 01 02 68 40 05 C0")),
        InitCommand("99", 0x99, hexToBytes("13 0B 00 01 02 99 40 01 01 02 01 C0")),
        InitCommand("AE", 0xAE, hexToBytes("13 07 00 01 02 AE 40 C0")),
        InitCommand("9F", 0x9F, hexToBytes("13 07 00 01 02 9F 40 C0")),
        InitCommand("BD", 0xBD, hexToBytes("13 07 00 01 02 BD 40 C0")),
        InitCommand("87", 0x87, hexToBytes("13 09 00 01 02 87 40 00 00 C0"))
    )

    fun clampSpeed(speed: Int): Int {
        return speed.coerceIn(-MAX_SLEW_SPEED, MAX_SLEW_SPEED)
    }

    fun clampDurationMs(durationMs: Long): Long {
        return durationMs.coerceIn(MIN_SLEW_DURATION_MS, MAX_SLEW_DURATION_MS)
    }

    /**
     * Chapter 3 & 7: Slew start (CMD 73).
     * Args: int32 LE hSpeed, int32 LE vSpeed, int32 LE 0x00000802.
     */
    fun buildDriveCommand(hSpeed: Int, vSpeed: Int): ByteArray {
        val safeH = clampSpeed(hSpeed)
        val safeV = clampSpeed(vSpeed)
        return byteArrayOf(0x13, 0x13, 0x00, 0x01, 0x02, 0x73, 0x40) +
            le32(safeH) +
            le32(safeV) +
            byteArrayOf(0x02, 0x08, 0x00, 0x00, 0xC0.toByte())
    }

    fun le32(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            ((value ushr 8) and 0xFF).toByte(),
            ((value ushr 16) and 0xFF).toByte(),
            ((value ushr 24) and 0xFF).toByte()
        )
    }

    fun readInt32Le(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    fun readUInt32Le(bytes: ByteArray, offset: Int): Long {
        return readInt32Le(bytes, offset).toLong() and 0xFFFFFFFFL
    }

    fun toHexString(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder(bytes.size * 3)
        for (i in bytes.indices) {
            if (i > 0) sb.append(' ')
            val b = bytes[i].toInt() and 0xFF
            sb.append(HEX_DIGITS[b ushr 4])
            sb.append(HEX_DIGITS[b and 0x0F])
        }
        return sb.toString()
    }

    fun toAsciiPreview(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v in 0x20..0x7E) {
                sb.append(v.toChar())
            } else {
                sb.append('.')
            }
        }
        return sb.toString()
    }

    fun formatGon(rawValue: Int): String {
        return String.format(Locale.US, "%.6f gon", rawValue / 1_000_000.0)
    }

    fun hexToBytes(hex: String): ByteArray {
        val tokens = hex.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return ByteArray(tokens.size) { index ->
            tokens[index].toInt(16).toByte()
        }
    }

    private val HEX_DIGITS = "0123456789ABCDEF".toCharArray()
}

data class S5Ack(
    val cmd: Int,
    val statusByte: Int,
    val data: ByteArray,
    val rawFrame: ByteArray
) {
    val isSuccess: Boolean get() = statusByte == 0x00
}

fun parseS5Ack(frame: ByteArray): S5Ack? {
    // Chapter 1.2:
    // No-arg ACK: 12 08 00 02 01 CMD 80 00 C0
    // Data response: 13 LL 00 02 01 CMD 80 00 [data...] C0
    if (frame.size < 9) return null
    val lead = frame[0].toInt() and 0xFF
    if (lead != 0x12 && lead != 0x13) return null
    if ((frame[3].toInt() and 0xFF) != 0x02) return null
    if ((frame[4].toInt() and 0xFF) != 0x01) return null
    if ((frame[6].toInt() and 0xFF) != 0x80) return null
    val cmd = frame[5].toInt() and 0xFF
    val statusByte = frame[7].toInt() and 0xFF
    val data = if (frame.size > 9) {
        frame.copyOfRange(8, frame.size - 1)
    } else {
        ByteArray(0)
    }
    return S5Ack(cmd = cmd, statusByte = statusByte, data = data, rawFrame = frame)
}

fun isEightBytePeriodicFrame(frame: ByteArray): Boolean {
    // Chapter 1.4: xx 00 F0 27 00 01 00 C0
    return frame.size == 8 &&
        (frame[1].toInt() and 0xFF) == 0x00 &&
        (frame[2].toInt() and 0xFF) == 0xF0 &&
        (frame[3].toInt() and 0xFF) == 0x27 &&
        (frame[4].toInt() and 0xFF) == 0x00 &&
        (frame[5].toInt() and 0xFF) == 0x01 &&
        (frame[6].toInt() and 0xFF) == 0x00 &&
        frame[7] == S5Protocol.FRAME_DELIMITER
}

sealed class ParsedPacket {
    data class StatusFrame(val raw: ByteArray) : ParsedPacket()
    data class DelimitedMessage(val raw: ByteArray) : ParsedPacket()
    data class UnframedNoise(val raw: ByteArray) : ParsedPacket()
}

/**
 * Buffers incoming SPP bytes and extracts:
 * 1) Fixed 64-byte status frames starting with 02 45 00 02 01 64 (never split on internal 0xC0)
 * 2) 0xC0-delimited protocol messages
 */
class S5StreamParser {
    private var buffer = ByteArray(0)
    private val maxBufferBytes = 16_384

    fun reset() {
        buffer = ByteArray(0)
    }

    fun feed(chunk: ByteArray, length: Int = chunk.size): List<ParsedPacket> {
        if (length <= 0) return emptyList()
        val combined = ByteArray(buffer.size + length)
        System.arraycopy(buffer, 0, combined, 0, buffer.size)
        System.arraycopy(chunk, 0, combined, buffer.size, length)
        buffer = combined

        val out = ArrayList<ParsedPacket>()
        while (buffer.isNotEmpty()) {
            val statusIdx = indexOfHeader(buffer, S5Protocol.STATUS_HEADER)
            val c0Idx = indexOfByte(buffer, S5Protocol.FRAME_DELIMITER)

            if (statusIdx == 0) {
                if (buffer.size < S5Protocol.STATUS_FRAME_LENGTH) {
                    // Wait for all 64 bytes of this status frame before checking 0xC0 inside payload
                    break
                }
                val frame = buffer.copyOfRange(0, S5Protocol.STATUS_FRAME_LENGTH)
                buffer = buffer.copyOfRange(S5Protocol.STATUS_FRAME_LENGTH, buffer.size)
                out.add(ParsedPacket.StatusFrame(frame))
                continue
            }

            if (c0Idx >= 0 && (statusIdx < 0 || c0Idx < statusIdx)) {
                val frame = buffer.copyOfRange(0, c0Idx + 1)
                buffer = buffer.copyOfRange(c0Idx + 1, buffer.size)
                out.add(ParsedPacket.DelimitedMessage(frame))
                continue
            }

            if (statusIdx > 0) {
                // Leading bytes before a 64-byte status header with no 0xC0 delimiter
                val noise = buffer.copyOfRange(0, statusIdx)
                buffer = buffer.copyOfRange(statusIdx, buffer.size)
                out.add(ParsedPacket.UnframedNoise(noise))
                continue
            }

            // Neither STATUS_HEADER nor 0xC0 found yet
            if (buffer.size > maxBufferBytes) {
                val dropLen = buffer.size - 1024
                val dropped = buffer.copyOfRange(0, dropLen)
                buffer = buffer.copyOfRange(dropLen, buffer.size)
                out.add(ParsedPacket.UnframedNoise(dropped))
            }
            break
        }
        return out
    }

    private fun indexOfByte(data: ByteArray, target: Byte): Int {
        for (i in data.indices) {
            if (data[i] == target) return i
        }
        return -1
    }

    private fun indexOfHeader(data: ByteArray, header: ByteArray): Int {
        if (data.size < header.size) return -1
        val limit = data.size - header.size
        for (i in 0..limit) {
            var matched = true
            for (j in header.indices) {
                if (data[i + j] != header[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return i
        }
        return -1
    }
}

data class S5StatusSnapshot(
    val seq: Int,
    val currentHaRaw: Int?,
    val currentVaRaw: Int?,
    val angleAccepted: Boolean,
    val discardedAngleCount: Int,
    val measuredHaRaw: Int,
    val measuredVaRaw: Int,
    val measuredDistRaw: Long,
    val auxValue: Long,
    val measurementValid: Boolean,
    val measurementUpdated: Boolean
)

/**
 * Stateful parser for 64-byte S5 status frames:
 * - Filters frames where HA or VA jumps by >= 40,000,000 from previous accepted value
 * - Validates distance (1..2,000,000) and aux (< 1000) and detects changes
 */
class S5StatusTracker {
    private var lastAcceptedHa: Int? = null
    private var lastAcceptedVa: Int? = null
    private var discardedAngles = 0

    // Resync protection only if >=3 consecutive frames agree closely after a large boundary wrap
    private var pendingCandidateHa: Int? = null
    private var pendingCandidateVa: Int? = null
    private var pendingCandidateCount = 0

    private var lastMeasHa: Int = 0
    private var lastMeasVa: Int = 0
    private var lastMeasDist: Long = 0L
    private var lastMeasAux: Long = 0L
    private var hasValidMeasurement: Boolean = false

    fun reset() {
        lastAcceptedHa = null
        lastAcceptedVa = null
        discardedAngles = 0
        pendingCandidateHa = null
        pendingCandidateVa = null
        pendingCandidateCount = 0
        lastMeasHa = 0
        lastMeasVa = 0
        lastMeasDist = 0L
        lastMeasAux = 0L
        hasValidMeasurement = false
    }

    fun processStatusFrame(frame: ByteArray): S5StatusSnapshot {
        require(frame.size == S5Protocol.STATUS_FRAME_LENGTH) {
            "Expected 64-byte status frame, got ${frame.size}"
        }

        val seq = frame[8].toInt() and 0xFF
        val measHa = S5Protocol.readInt32Le(frame, 23)
        val measVa = S5Protocol.readInt32Le(frame, 27)
        val curHa = S5Protocol.readInt32Le(frame, 31)
        val curVa = S5Protocol.readInt32Le(frame, 35)
        val distRaw = S5Protocol.readUInt32Le(frame, 55)
        val auxVal = S5Protocol.readUInt32Le(frame, 59)

        val prevHa = lastAcceptedHa
        val prevVa = lastAcceptedVa
        var angleAccepted = false

        if (prevHa == null || prevVa == null) {
            lastAcceptedHa = curHa
            lastAcceptedVa = curVa
            angleAccepted = true
            pendingCandidateCount = 0
        } else {
            val dHa = abs(curHa.toLong() - prevHa.toLong())
            val dVa = abs(curVa.toLong() - prevVa.toLong())
            if (dHa < S5Protocol.ANGLE_JUMP_DISCARD_THRESHOLD &&
                dVa < S5Protocol.ANGLE_JUMP_DISCARD_THRESHOLD
            ) {
                lastAcceptedHa = curHa
                lastAcceptedVa = curVa
                angleAccepted = true
                pendingCandidateCount = 0
            } else {
                // Discard spike frame
                discardedAngles++
                val candHa = pendingCandidateHa
                val candVa = pendingCandidateVa
                if (candHa != null && candVa != null &&
                    abs(curHa.toLong() - candHa.toLong()) < 5_000_000L &&
                    abs(curVa.toLong() - candVa.toLong()) < 5_000_000L
                ) {
                    pendingCandidateCount++
                } else {
                    pendingCandidateHa = curHa
                    pendingCandidateVa = curVa
                    pendingCandidateCount = 1
                }
                // Allow recovery only after 3 consistent frames (e.g., 400->0 gon circle wrap)
                if (pendingCandidateCount >= 3) {
                    lastAcceptedHa = curHa
                    lastAcceptedVa = curVa
                    angleAccepted = true
                    pendingCandidateCount = 0
                }
            }
        }

        val validMeas = distRaw in S5Protocol.MIN_VALID_DISTANCE_RAW..S5Protocol.MAX_VALID_DISTANCE_RAW &&
            auxVal < S5Protocol.MAX_VALID_AUX_EXCLUSIVE

        var measUpdated = false
        if (validMeas) {
            if (!hasValidMeasurement ||
                measHa != lastMeasHa ||
                distRaw != lastMeasDist ||
                auxVal != lastMeasAux
            ) {
                lastMeasHa = measHa
                lastMeasVa = measVa
                lastMeasDist = distRaw
                lastMeasAux = auxVal
                hasValidMeasurement = true
                measUpdated = true
            }
        }

        return S5StatusSnapshot(
            seq = seq,
            currentHaRaw = lastAcceptedHa,
            currentVaRaw = lastAcceptedVa,
            angleAccepted = angleAccepted,
            discardedAngleCount = discardedAngles,
            measuredHaRaw = lastMeasHa,
            measuredVaRaw = lastMeasVa,
            measuredDistRaw = lastMeasDist,
            auxValue = lastMeasAux,
            measurementValid = hasValidMeasurement,
            measurementUpdated = measUpdated
        )
    }
}

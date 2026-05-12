package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.domain.model.PrinterStatus
import com.valt.upm.printer.domain.model.PrinterStatus.TriState

/**
 * Parses the ASB (Automatic Status Back) byte returned by ESC/POS `DLE EOT 1`.
 * If the byte does not look like a valid status reply, returns UNKNOWN tristates.
 *
 * Bit layout (Epson spec):
 *   bit 0,1 fixed: 0,1
 *   bit 2 — drawer kick connector pin 3 (1 = HIGH)
 *   bit 3 — offline (1 = offline)
 *   bit 4 fixed 1
 *   bit 5 — wait for online recovery (1 = waiting)
 *   bit 6 — paper feed button pressed
 *   bit 7 fixed 0
 */
internal object EscPosStatusParser {

    fun parse(raw: ByteArray, reachable: Boolean): PrinterStatus {
        if (raw.isEmpty()) {
            return PrinterStatus(reachable = reachable, rawAsbBytes = raw)
        }
        val b = raw[0].toInt() and 0xFF
        val looksValid = (b and 0b1001_0011) == 0b0001_0010
        if (!looksValid) {
            return PrinterStatus(reachable = reachable, rawAsbBytes = raw)
        }
        val offline = (b shr 3) and 0x01 == 1
        val online = if (offline) TriState.NO else TriState.YES

        // Try to extract paper / cover from extended ASB bytes if present.
        val (cover, paper) = parseExtended(raw)

        return PrinterStatus(
            reachable = reachable,
            online = online,
            paperPresent = paper,
            coverClosed = cover,
            rawAsbBytes = raw
        )
    }

    private fun parseExtended(raw: ByteArray): Pair<TriState, TriState> {
        // ASB transmits 4 bytes when extended: status / error / offline / paper-roll
        if (raw.size < 4) return TriState.UNKNOWN to TriState.UNKNOWN

        val offlineByte = raw[1].toInt() and 0xFF
        val coverOpen = (offlineByte shr 2) and 0x01 == 1

        val paperByte = raw[3].toInt() and 0xFF
        // bits 2-3 near-end, bits 5-6 end (encoded as paired bits per spec)
        val paperEnd = ((paperByte shr 5) and 0x03) != 0

        val cover = if (coverOpen) TriState.NO else TriState.YES
        val paper = if (paperEnd) TriState.NO else TriState.YES
        return cover to paper
    }
}

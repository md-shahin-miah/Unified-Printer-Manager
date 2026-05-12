package com.valt.upm.printer.domain.model

/**
 * Real-time status snapshot from a connected printer. Many cheap thermal printers
 * over Bluetooth Classic do not support status reads — in that case all flags are
 * [TriState.UNKNOWN] and only [reachable] is meaningful.
 */
data class PrinterStatus(
    val reachable: Boolean,
    val online: TriState = TriState.UNKNOWN,
    val paperPresent: TriState = TriState.UNKNOWN,
    val coverClosed: TriState = TriState.UNKNOWN,
    val cutterOk: TriState = TriState.UNKNOWN,
    val overheated: TriState = TriState.UNKNOWN,
    val voltageOk: TriState = TriState.UNKNOWN,
    val rawAsbBytes: ByteArray? = null
) {
    enum class TriState { YES, NO, UNKNOWN }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PrinterStatus) return false
        if (reachable != other.reachable) return false
        if (online != other.online) return false
        if (paperPresent != other.paperPresent) return false
        if (coverClosed != other.coverClosed) return false
        if (cutterOk != other.cutterOk) return false
        if (overheated != other.overheated) return false
        if (voltageOk != other.voltageOk) return false
        if (rawAsbBytes != null) {
            if (other.rawAsbBytes == null) return false
            if (!rawAsbBytes.contentEquals(other.rawAsbBytes)) return false
        } else if (other.rawAsbBytes != null) return false
        return true
    }

    override fun hashCode(): Int {
        var result = reachable.hashCode()
        result = 31 * result + online.hashCode()
        result = 31 * result + paperPresent.hashCode()
        result = 31 * result + coverClosed.hashCode()
        result = 31 * result + cutterOk.hashCode()
        result = 31 * result + overheated.hashCode()
        result = 31 * result + voltageOk.hashCode()
        result = 31 * result + (rawAsbBytes?.contentHashCode() ?: 0)
        return result
    }
}

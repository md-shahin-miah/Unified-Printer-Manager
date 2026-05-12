package com.valt.upm.printer.data.protocol

import com.valt.upm.printer.domain.model.Protocol
import com.valt.upm.printer.domain.protocol.CommandEncoder

internal object EncoderFactory {
    fun create(protocol: Protocol): CommandEncoder = when (protocol) {
        Protocol.ESC_POS -> EscPosEncoder()
        Protocol.CPCL -> CpclEncoder()
        Protocol.ZPL -> ZplEncoder()
        Protocol.TSPL -> TsplEncoder()
        Protocol.RAW -> RawEncoder()
        // AUTO should be resolved by the repository before reaching here.
        // Defensive fallback: ESC/POS works on the broadest set of printers.
        Protocol.AUTO -> EscPosEncoder()
    }
}

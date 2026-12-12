package org.boxtheta.ui.editors

object HexFixtures {
    /** 96 bytes: a small record with a magic, text and counters. */
    val bytes96: ByteArray = ByteArray(96) { i ->
        when (i) {
            in 0..3 -> "BXTA"[i].code
            in 16..31 -> "core0.vdd_0v85\u0000\u0000"[i - 16].code
            else -> (i * 37 + 11) and 0xFF
        }.toByte()
    }

    /** The mockup's state: 96 bytes, two bytes changed, a 4-byte selection at 0x24, overwrite mode. */
    fun referenceState(): HexEditorState = HexEditorState(HexBytes.of(bytes96)).apply {
        apply(HexEdit.Overwrite(0x0A, HexBytes.of(0xFF)))
        apply(HexEdit.Overwrite(0x31, HexBytes.of(0x42)))
        history.seal()
        view.select(0x24..0x27)
    }

    val envelopeRegions = listOf(
        HexRegion(0..3, "Header", HexRegionTone.Neutral, "format and version"),
        HexRegion(4..15, "Nonce", HexRegionTone.Nominal, "12-byte nonce"),
        HexRegion(16..79, "Ciphertext", HexRegionTone.Caution),
        HexRegion(80..95, "Tag", HexRegionTone.Fault, "16-byte authentication tag"),
    )
}

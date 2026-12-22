package com.stripcheck.app.ml

/** What was read from a strip, box or bill line. Blank means "not read". */
data class StripFields(
    val brand: String = "",
    val generic: String = "",
    val strength: String = "",
    val maker: String = "",
    val batch: String = "",
    val mfg: String = "",
    val exp: String = "",
    /** Fields the user should compare with the strip. */
    val doubtful: Set<Field> = emptySet(),
    val raw: String = "",
) {
    enum class Field { BRAND, GENERIC, STRENGTH, MAKER, BATCH, EXP }

    val isEmpty get() = listOf(brand, generic, strength, maker, batch, mfg, exp).all { it.isBlank() }

    /** Keeps this item's values and takes the missing ones from [other]. */
    fun orElse(other: StripFields) = copy(
        brand = brand.ifBlank { other.brand }, generic = generic.ifBlank { other.generic },
        strength = strength.ifBlank { other.strength }, maker = maker.ifBlank { other.maker },
        batch = batch.ifBlank { other.batch }, mfg = mfg.ifBlank { other.mfg }, exp = exp.ifBlank { other.exp },
    )
}

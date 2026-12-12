package com.tareas.diarias.data

import java.text.NumberFormat

private val moneyFormat: NumberFormat = NumberFormat.getNumberInstance(ES).apply {
    minimumFractionDigits = 0
    maximumFractionDigits = 2
}

/** "$ 25.000,5" con formato argentino. */
fun formatMoney(v: Double): String {
    val f = moneyFormat.format(v)
    // Si tiene un solo decimal, completar a dos ("12,5" → "12,50").
    val sep = f.lastIndexOf(',')
    val fixed = if (sep >= 0 && f.length - sep == 2) f + "0" else f
    return "$ $fixed"
}

/**
 * Lee un importe escrito a la argentina o no: "25.000", "25000,50", "1.234.567,8", "12.5", "$ 3000".
 * Devuelve null si no hay un número.
 */
fun parseAmount(raw: String): Double? {
    var s = raw.trim().replace("$", "").replace(" ", "").replace("\u00A0", "")
    if (s.isEmpty()) return null
    if (s.contains(',')) {
        s = s.replace(".", "").replace(',', '.')
    } else if (s.count { it == '.' } > 1 || Regex("\\.\\d{3}$").containsMatchIn(s)) {
        // "25.000" o "1.234.567": puntos de miles
        s = s.replace(".", "")
    }
    return s.toDoubleOrNull()
}

/** Separa "Carne 25.000" en ("Carne", 25000.0). Si no hay número al final, el importe es null. */
fun splitConceptAmount(line: String): Pair<String, Double?> {
    val m = Regex("^(.*?)[\\s:=\\-]*\\$?\\s*([\\d][\\d.,]*)$").find(line.trim())
    if (m != null) {
        val concept = m.groupValues[1].trim()
        val amount = parseAmount(m.groupValues[2])
        if (concept.isNotEmpty() && amount != null) return concept to amount
    }
    return line.trim() to null
}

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

// ---------------------------------------------------------------------- Reparto

/** Cómo queda cada persona: lo que pagó y su saldo (+ recibe, − pone). */
data class PersonBalance(val name: String, val paid: Double, val balance: Double, val anonymous: Boolean)

/** Un pago para saldar cuentas. */
data class Transfer(val from: String, val to: String, val amount: Double)

data class Settlement(
    /** Comensales usados en la cuenta (nunca menos que las personas que pagaron). */
    val people: Int,
    val total: Double,
    /** Lo que le toca a cada uno. */
    val share: Double,
    val balances: List<PersonBalance>,
    val transfers: List<Transfer>,
    /** Gastos sin indicar quién pagó: se toman como pagados entre todos por partes iguales. */
    val unassigned: Double,
)

/**
 * Divide los gastos en partes iguales entre [people] comensales.
 * Los que figuran como "pagó" son personas con nombre; el resto de los comensales son "Otro 1", "Otro 2"…
 * Devuelve el saldo de cada uno y los pagos mínimos para quedar a mano.
 */
fun settle(items: List<ListItemEntity>, people: Int): Settlement {
    val total = items.sumOf { it.amount ?: 0.0 }
    // Nombres en orden de aparición, sin repetir (sin distinguir mayúsculas).
    val names = LinkedHashMap<String, String>()
    for (i in items) {
        val n = i.paidBy.trim()
        if (n.isNotEmpty()) names.putIfAbsent(n.lowercase(), n)
    }
    val n = maxOf(people, names.size, 1)
    val paidBy = HashMap<String, Double>()
    var unassigned = 0.0
    for (i in items) {
        val a = i.amount ?: 0.0
        val key = i.paidBy.trim().lowercase()
        if (key.isEmpty()) unassigned += a else paidBy[key] = (paidBy[key] ?: 0.0) + a
    }
    // Lo no asignado se considera puesto entre todos por igual: sólo se reparte lo asignado.
    val share = total / n
    val assignedShare = (total - unassigned) / n

    val balances = ArrayList<PersonBalance>()
    for ((key, name) in names) {
        val paid = paidBy[key] ?: 0.0
        balances += PersonBalance(name, paid, paid - assignedShare, anonymous = false)
    }
    for (k in 1..(n - names.size)) {
        balances += PersonBalance("Otro $k", 0.0, -assignedShare, anonymous = true)
    }

    // Pagos: los que deben le pagan a los que tienen a favor, empezando por los montos más grandes.
    val cred = balances.filter { it.balance > 0.005 }.sortedByDescending { it.balance }
    val debt = balances.filter { it.balance < -0.005 }.sortedBy { it.balance }
    val credLeft = DoubleArray(cred.size) { cred[it].balance }
    val debtLeft = DoubleArray(debt.size) { -debt[it].balance }
    val transfers = ArrayList<Transfer>()
    var ci = 0
    var di = 0
    while (ci < cred.size && di < debt.size) {
        val amt = minOf(credLeft[ci], debtLeft[di])
        if (amt > 0.005) transfers += Transfer(debt[di].name, cred[ci].name, amt)
        credLeft[ci] -= amt
        debtLeft[di] -= amt
        if (credLeft[ci] <= 0.005) ci++
        if (debtLeft[di] <= 0.005) di++
    }
    return Settlement(n, total, share, balances, transfers, unassigned)
}

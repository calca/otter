package com.calmotter.app

/**
 * Esegue [block] e scarta di proposito ogni errore: per operazioni il cui
 * fallimento non cambia nulla (chiudere un socket già chiuso, togliere un
 * receiver mai registrato). Come `runCatching`, ma senza un `Result` che
 * resterebbe inutilizzato. Se l'esito serve, usare `runCatching`.
 */
internal inline fun ignoringErrors(block: () -> Unit) {
    try {
        block()
    } catch (_: Throwable) {
        // Voluto: vedi sopra.
    }
}

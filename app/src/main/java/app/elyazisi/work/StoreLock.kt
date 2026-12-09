package app.elyazisi.work

/** Process-wide lock so the expiry worker and the app never interleave project writes. */
object StoreLock

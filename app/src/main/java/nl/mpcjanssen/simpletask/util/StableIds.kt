package nl.mpcjanssen.simpletask.util

/**
 * Central helper for stable integer ids derived from stable task ids. Java
 * String.hashCode is specified to be deterministic across platforms and runs, so it is
 * safe for notification ids and PendingIntent request codes.
 */
object StableIds {
    /**
     * Deterministic Int for a stable task id. Same id always yields the same value,
     * which lets the app cancel exactly the notification or PendingIntent it created.
     */
    fun stableIntId(id: String): Int {
        return id.hashCode()
    }
}

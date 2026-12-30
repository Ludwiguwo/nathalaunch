package org.nathalaunch.launcher

/** Track interruptions by time away, independent of how long the app has been open. */
class BreakTimer(private val launch: Long) {
    var since: Long = launch
        private set
    var foreground = false
        private set
    private var left: Long? = null

    fun resume(at: Long) {
        if (at < launch || foreground) return
        val pause = left ?: launch
        if (at - pause > GRACE) since = at
        left = null
        foreground = true
    }

    fun pause(at: Long) {
        if (at < launch || !foreground) return
        left = at
        foreground = false
    }

    fun brieflyAway(now: Long) = left?.let { now - it in 0..GRACE } == true

    companion object {
        const val GRACE = 90_000L
        fun next(after: Int): Int? = listOf(5, 10, 20, 30, 45, 60, 90, 120, 180, 240).firstOrNull { it > after }
    }
}

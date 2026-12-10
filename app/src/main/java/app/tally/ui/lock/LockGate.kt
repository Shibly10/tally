package app.tally.ui.lock

/**
 * Lets a flow that deliberately sends the user to another app (camera, gallery) say
 * "don't lock when I come back". Time-boxed so a forgotten clear cannot leave the app
 * unlocked for good.
 */
object LockGate {
    @Volatile
    private var bypassUntil = 0L

    val isBypassing: Boolean get() = System.currentTimeMillis() < bypassUntil

    fun allowBackgroundFor(millis: Long) {
        bypassUntil = System.currentTimeMillis() + millis
    }

    fun clear() {
        bypassUntil = 0L
    }
}

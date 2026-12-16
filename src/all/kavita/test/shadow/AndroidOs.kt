@file:Suppress("ktlint:standard:filename", "unused", "UNUSED_PARAMETER")

package android.os

class Looper private constructor() {
    companion object {
        private val main = Looper()

        @JvmStatic fun getMainLooper(): Looper = main
    }
}

/** Runs posted work at once, which is what a single-threaded test wants. */
class Handler(
    looper: Looper?,
) {
    fun post(r: Runnable): Boolean {
        r.run()
        return true
    }
}

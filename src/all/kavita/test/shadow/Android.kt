@file:Suppress("ktlint:standard:filename", "unused", "UNUSED_PARAMETER", "ktlint:standard:no-multi-spaces")

package android.util

object Log {
    val lines = java.util.concurrent.CopyOnWriteArrayList<String>()

    private fun add(
        level: String,
        tag: String?,
        msg: String?,
    ): Int {
        lines += "$level/$tag: $msg"
        return 0
    }

    @JvmStatic fun v(
        tag: String?,
        msg: String?,
    ): Int = add("V", tag, msg)

    @JvmStatic fun v(
        tag: String?,
        msg: String?,
        tr: Throwable?,
    ): Int = add("V", tag, msg)

    @JvmStatic fun d(
        tag: String?,
        msg: String?,
    ): Int = add("D", tag, msg)

    @JvmStatic fun d(
        tag: String?,
        msg: String?,
        tr: Throwable?,
    ): Int = add("D", tag, msg)

    @JvmStatic fun i(
        tag: String?,
        msg: String?,
    ): Int = add("I", tag, msg)

    @JvmStatic fun w(
        tag: String?,
        msg: String?,
    ): Int = add("W", tag, msg)

    @JvmStatic fun w(
        tag: String?,
        msg: String?,
        tr: Throwable?,
    ): Int = add("W", tag, msg)

    @JvmStatic fun e(
        tag: String?,
        msg: String?,
    ): Int = add("E", tag, msg)

    @JvmStatic fun e(
        tag: String?,
        msg: String?,
        tr: Throwable?,
    ): Int = add("E", tag, msg)

    @JvmStatic fun isLoggable(
        tag: String?,
        level: Int,
    ): Boolean = false

    @JvmStatic fun println(
        priority: Int,
        tag: String?,
        msg: String?,
    ): Int = add("P$priority", tag, msg)

    @JvmStatic fun getStackTraceString(tr: Throwable?): String = tr?.stackTraceToString().orEmpty()
}

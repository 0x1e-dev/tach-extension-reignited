@file:Suppress("ktlint:standard:filename", "unused", "UNUSED_PARAMETER")

package android.view

open class View {
    var isEnabled: Boolean = true
    var root: View? = null

    /** The dialog's button, which the extension disables while an input is invalid. */
    var positiveButton: View? = null

    val rootView: View get() = root ?: this

    @Suppress("UNCHECKED_CAST")
    fun <T : View> findViewById(id: Int): T? = positiveButton as T?
}

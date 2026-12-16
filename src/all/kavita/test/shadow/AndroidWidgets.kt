@file:Suppress("ktlint:standard:filename", "unused", "UNUSED_PARAMETER")

package android.widget

import android.content.Context
import android.text.TextWatcher
import android.view.View

class Toast private constructor(
    val text: CharSequence,
) {
    fun show() {
        shown += text.toString()
    }

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1

        val shown = java.util.concurrent.CopyOnWriteArrayList<String>()

        @JvmStatic fun makeText(
            context: Context?,
            text: CharSequence,
            duration: Int,
        ): Toast = Toast(text)
    }
}

class Button : View()

class EditText : View() {
    var inputType: Int = 0
    var error: CharSequence? = null
    val watchers = mutableListOf<TextWatcher>()

    fun addTextChangedListener(watcher: TextWatcher) {
        watchers += watcher
    }
}

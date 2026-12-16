@file:Suppress("ktlint:standard:filename", "unused", "UNUSED_PARAMETER")

package android.app

import android.content.Context
import android.content.DialogInterface

open class AlertDialog {
    class Builder(
        val context: Context?,
    ) {
        var title: CharSequence? = null
        var message: CharSequence? = null
        var positiveText: CharSequence? = null
        var negativeText: CharSequence? = null
        var positive: DialogInterface.OnClickListener? = null
        var negative: DialogInterface.OnClickListener? = null

        fun setTitle(t: CharSequence?): Builder = apply { title = t }

        fun setMessage(m: CharSequence?): Builder = apply { message = m }

        fun setPositiveButton(
            text: CharSequence?,
            l: DialogInterface.OnClickListener?,
        ): Builder =
            apply {
                positiveText = text
                positive = l
            }

        fun setNegativeButton(
            text: CharSequence?,
            l: DialogInterface.OnClickListener?,
        ): Builder =
            apply {
                negativeText = text
                negative = l
            }

        fun show(): AlertDialog {
            check(!failOnShow) { "no dialogs on this host" }
            last = this
            return AlertDialog()
        }
    }

    companion object {
        /** The last dialog a test caused to be shown. */
        @Volatile
        var last: Builder? = null

        /** Makes [Builder.show] throw, like a host that cannot show dialogs. */
        @Volatile
        var failOnShow = false
    }
}

@file:Suppress("ktlint:standard:filename", "unused", "UNUSED_PARAMETER")

package androidx.preference

import android.content.Context
import android.widget.EditText

open class Preference {
    fun interface OnPreferenceChangeListener {
        fun onPreferenceChange(
            preference: Preference,
            newValue: Any?,
        ): Boolean
    }

    fun interface OnPreferenceClickListener {
        fun onPreferenceClick(preference: Preference): Boolean
    }

    var changeListener: OnPreferenceChangeListener? = null
    var clickListener: OnPreferenceClickListener? = null
    var title: CharSequence? = null
    var summary: CharSequence? = null
    var key: String? = null
    var defaultValueSet: Any? = null
    var enabledValue = true
    var visibleValue = true

    fun setOnPreferenceChangeListener(l: OnPreferenceChangeListener?) {
        changeListener = l
    }

    fun setOnPreferenceClickListener(l: OnPreferenceClickListener?) {
        clickListener = l
    }

    fun setEnabled(value: Boolean) {
        enabledValue = value
    }

    fun setVisible(value: Boolean) {
        visibleValue = value
    }

    fun setDefaultValue(value: Any?) {
        defaultValueSet = value
    }

    /** What the settings screen does when the user confirms a new value. */
    fun userChanges(value: Any?): Boolean = changeListener?.onPreferenceChange(this, value) ?: true
}

abstract class DialogPreference : Preference() {
    var dialogTitle: CharSequence? = null
    var dialogMessage: CharSequence? = null
}

class EditTextPreference(
    context: Context?,
) : DialogPreference() {
    fun interface OnBindEditTextListener {
        fun onBindEditText(editText: EditText)
    }

    var text: String? = null
    var bindListener: OnBindEditTextListener? = null

    fun setOnBindEditTextListener(l: OnBindEditTextListener?) {
        bindListener = l
    }
}

class MultiSelectListPreference(
    context: Context?,
) : DialogPreference() {
    var entries: Array<CharSequence>? = null
    var entryValues: Array<CharSequence>? = null
    var values: Set<String>? = null
}

open class TwoStatePreference(
    context: Context?,
) : Preference() {
    var isChecked = false
    var summaryOn: CharSequence? = null
    var summaryOff: CharSequence? = null
}

class SwitchPreferenceCompat(
    context: Context?,
) : TwoStatePreference(context)

class PreferenceScreen {
    val preferences = mutableListOf<Preference>()
    val context: Context? = null

    /** A key the host refuses, so [addPreference] throws for it. */
    var rejectKey: String? = null

    fun addPreference(p: Preference): Boolean {
        check(p.key == null || p.key != rejectKey) { "rejected ${p.key}" }
        return preferences.add(p)
    }
}

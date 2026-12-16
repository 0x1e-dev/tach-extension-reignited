package eu.kanade.tachiyomi.extension.all.kavita

import android.app.AlertDialog
import android.text.Editable
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.preference.EditTextPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

class KavitaSettingsTest {
    private val fx = Fixture()

    @Before
    fun reset() {
        Toast.shown.clear()
        AlertDialog.last = null
        AlertDialog.failOnShow = false
    }

    @After
    fun tearDown() {
        AlertDialog.failOnShow = false
        fx.close()
    }

    private fun screenOf(source: Kavita): PreferenceScreen = PreferenceScreen().also { source.setupPreferenceScreen(it) }

    private fun PreferenceScreen.pref(key: String): Preference = preferences.first { it.key == key }

    private val switches = listOf("GroupTags", "LastVolumeCover", "showEpub", "RdDate", "ReleaseDate")

    @Test
    fun `the screen lists every setting`() {
        val screen = screenOf(fx.source())

        assertEquals(
            listOf(KavitaConstants.customSourceNamePref, "Address", KavitaConstants.customHeadersPref) + switches +
                listOf("chapterTitleFormat", "scanlatorFormat", KavitaConstants.allowedLibrariesFeedPref, KavitaConstants.allowedLibrariesSearchPref, "reset_preferences"),
            screen.preferences.map { it.key },
        )
    }

    @Test
    fun `the address summary hides the key`() {
        val configured = screenOf(fx.source()).pref("Address") as EditTextPreference
        assertFalse(configured.summary.toString().contains(fx.apiKey))
        assertTrue(configured.summary.toString().isNotEmpty())

        fx.app.stores.clear()
        val fresh = screenOf(fx.source(configured = false)).pref("Address") as EditTextPreference
        assertEquals(fx.sources.last().intl["pref_opds_summary"], fresh.summary)
        assertEquals("", fresh.defaultValueSet)
    }

    @Test
    fun `the source name is saved and a restart is asked for`() {
        val source = fx.source()
        val pref = screenOf(source).pref(KavitaConstants.customSourceNamePref)

        assertTrue(pref.userChanges("Home server"))

        assertEquals("Home server", fx.prefs().getString(KavitaConstants.customSourceNamePref, null))
        assertTrue(Toast.shown.contains(source.intl["restartapp_settings"]))
    }

    @Test
    fun `switches save their value`() {
        val screen = screenOf(fx.source())

        switches.forEach { key ->
            val pref = screen.pref(key) as SwitchPreferenceCompat
            assertTrue(key, pref.userChanges(true))
            assertTrue(key, fx.prefs().getBoolean(key, false))
            assertTrue(key, pref.userChanges(false))
            assertFalse(key, fx.prefs().getBoolean(key, true))
        }
    }

    @Test
    fun `template settings are plain text preferences and show the current format`() {
        fx.prefs().edit().putString("chapterTitleFormat", "\$No").commit()
        val source = fx.source()
        val screen = screenOf(source)

        val chapter = screen.pref("chapterTitleFormat") as EditTextPreference
        val scanlator = screen.pref("scanlatorFormat") as EditTextPreference

        assertEquals(source.intl.format("pref_chapter_title_format_summary", "\$No"), chapter.summary)
        assertEquals("\$CleanTitle", chapter.defaultValueSet)
        assertEquals("\$Type", scanlator.defaultValueSet)
        assertTrue(chapter.userChanges("anything"))
        assertFalse(Toast.shown.any { it.startsWith("Restart Mihon") })
    }

    @Test
    fun `library lists offer the libraries of the server and save the choice`() {
        fx.metadata(libraries = """[{"id":1,"name":"Manga","type":0},{"id":2,"name":"Comics","type":1}]""")
        val source = fx.source()
        fx.awaitMetadata()
        val screen = screenOf(source)

        listOf(KavitaConstants.allowedLibrariesFeedPref, KavitaConstants.allowedLibrariesSearchPref).forEach { key ->
            val pref = screen.pref(key) as MultiSelectListPreference
            assertEquals(listOf("Manga", "Comics"), pref.entries!!.map { it.toString() })
            assertEquals(listOf("Manga", "Comics"), pref.entryValues!!.map { it.toString() })
            assertTrue(pref.userChanges(setOf("Comics")))
            assertEquals(setOf("Comics"), fx.prefs().getStringSet(key, null))
        }
    }

    // --- custom headers ---------------------------------------------------------------------

    private fun editable(text: String): Editable =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Editable::class.java)) { _, method, _ ->
            if (method.name == "toString") text else null
        } as Editable

    @Test
    fun `custom headers are validated while typing`() {
        val pref = screenOf(fx.source()).pref(KavitaConstants.customHeadersPref) as EditTextPreference
        val edit = EditText()
        val button = Button()
        edit.root = View0(button)
        pref.bindListener!!.onBindEditText(edit)

        assertEquals(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, edit.inputType)
        val watcher = edit.watchers.single()
        watcher.beforeTextChanged("", 0, 0, 0)
        watcher.onTextChanged("", 0, 0, 0)

        watcher.afterTextChanged(editable("X-Proxy: yes"))
        assertNull(edit.error)
        assertTrue(button.isEnabled)

        watcher.afterTextChanged(editable("Authorization: nope"))
        assertEquals(fx.sources.single().intl["pref_custom_headers_invalid"], edit.error)
        assertFalse(button.isEnabled)

        watcher.afterTextChanged(editable("  "))
        assertNull(edit.error)
        assertTrue(button.isEnabled)

        runCatching { watcher.afterTextChanged(null) }.also { assertTrue(it.exceptionOrNull() is IllegalArgumentException) }
    }

    @Test
    fun `custom headers are only accepted when valid`() {
        val pref = screenOf(fx.source()).pref(KavitaConstants.customHeadersPref)

        assertTrue(pref.userChanges("X-Proxy: yes"))
        assertTrue(pref.userChanges(""))
        assertFalse(pref.userChanges("not a header"))
        assertFalse(pref.userChanges(42))
    }

    // --- the address ------------------------------------------------------------------------

    private fun addressPref(source: Kavita) = screenOf(source).pref("Address") as EditTextPreference

    @Test
    fun `a new address is saved, the old session is dropped and the filters reload`() {
        fx.metadata(genres = """[{"id":1,"title":"Action"}]""")
        val source = fx.source()
        fx.awaitMetadata()
        val pref = addressPref(source)
        val newAddress = "${fx.base}/api/opds/other-key"

        assertFalse("the framework must not store the raw value", pref.userChanges(newAddress))

        assertEquals(newAddress, fx.prefs().getString("Address", null))
        assertEquals("other-key", fx.prefs().getString("APIKEY", null))
        assertEquals(newAddress, pref.text)
        assertFalse(pref.summary.toString().contains("other-key"))
        waitFor { fx.requestsTo("/api/Plugin/authenticate").size >= 2 }
    }

    @Test
    fun `a bad address is explained and not saved`() {
        val source = fx.source()
        val pref = addressPref(source)

        assertFalse(pref.userChanges("no-scheme-here"))
        assertFalse(pref.userChanges("${fx.base}/not/opds"))

        assertEquals(fx.address, fx.prefs().getString("Address", null))
        assertTrue(Toast.shown.contains(source.intl["login_errors_missing_scheme"]))
    }

    @Test
    fun `an address used by another source is refused`() {
        fx.source("2")
        fx.prefs("2").edit().putString(KavitaConstants.customSourceNamePref, "Second").commit()
        val first = fx.source("1")
        val pref = addressPref(first)

        assertFalse(pref.userChanges(fx.address))

        assertTrue(Toast.shown.contains(first.intl["pref_opds_duplicated_source_url"] + ": Second"))
    }

    @Test
    fun `the same address in the same source is no duplicate`() {
        val first = fx.source("1")
        fx.source("2")
        // without its address the login of source 2 cannot write the api url back
        fx.prefs("2").edit().remove("APIURL").remove("Address").commit()

        assertFalse(addressPref(first).userChanges(fx.address))

        assertFalse(Toast.shown.any { it.startsWith(first.intl["pref_opds_duplicated_source_url"]) })
    }

    @Test
    fun `a password style address field hides what is typed`() {
        val source = fx.source()
        val method =
            Kavita::class.java.declaredMethods.first { it.name == "editTextPreference" && it.parameterCount == 6 }.apply { isAccessible = true }

        val pref = method.invoke(source, PreferenceScreen(), "Key", "Title", "", "Summary", true) as EditTextPreference
        val edit = EditText()
        pref.bindListener!!.onBindEditText(edit)

        assertEquals(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, edit.inputType)
    }

    // --- reset ------------------------------------------------------------------------------

    private fun resetPref(screen: PreferenceScreen) = screen.pref("reset_preferences")

    @Test
    fun `reset asks first and then clears everything but the templates`() {
        fx.prefs().edit().putString("chapterTitleFormat", "\$No").putString("scanlatorFormat", "\$Pages").putBoolean("GroupTags", true).commit()
        val source = fx.source()
        val pref = resetPref(screenOf(source))

        assertTrue(pref.clickListener!!.onPreferenceClick(pref))
        val dialog = AlertDialog.last!!
        assertEquals(source.intl["dialog_reset_title"], dialog.title)
        assertEquals(source.intl["dialog_reset_message"], dialog.message)
        assertEquals(source.intl["dialog_reset_negative"], dialog.negativeText)
        assertNull(dialog.negative)
        assertTrue("nothing is cleared before the user confirms", fx.prefs().getBoolean("GroupTags", false))

        dialog.positive!!.onClick(null, 0)

        assertFalse(fx.prefs().contains("GroupTags"))
        assertFalse(fx.prefs().contains("Address"))
        assertEquals("\$No", fx.prefs().getString("chapterTitleFormat", null))
        assertEquals("\$Pages", fx.prefs().getString("scanlatorFormat", null))
        assertTrue(Toast.shown.contains(source.intl["toast_settings_reset"]))
    }

    @Test
    fun `reset reports a store that cannot be cleared`() {
        val source = fx.source()
        val pref = resetPref(screenOf(source))
        pref.clickListener!!.onPreferenceClick(pref)
        fx.prefs().failOnClear = true

        val e = runCatching { AlertDialog.last!!.positive!!.onClick(null, 0) }.exceptionOrNull()

        assertTrue(e is java.io.IOException)
        assertTrue(e!!.message!!.startsWith("Failed to reset preferences"))
    }

    @Test
    fun `a host without dialogs still gets a working screen`() {
        val source = fx.source()
        val pref = resetPref(screenOf(source))
        AlertDialog.failOnShow = true

        assertTrue(pref.clickListener!!.onPreferenceClick(pref))
        assertNull(AlertDialog.last)
    }

    @Test
    fun `a host that refuses the reset setting still gets the others`() {
        val screen = PreferenceScreen().apply { rejectKey = "reset_preferences" }

        fx.source().setupPreferenceScreen(screen)

        assertTrue(screen.preferences.none { it.key == "reset_preferences" })
        assertTrue(screen.preferences.any { it.key == KavitaConstants.allowedLibrariesSearchPref })
    }
}

/** A dialog root that hands out [button] as its positive button. */
private class View0(
    button: Button,
) : android.view.View() {
    init {
        positiveButton = button
    }
}

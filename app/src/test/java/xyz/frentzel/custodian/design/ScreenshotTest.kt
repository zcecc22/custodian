package xyz.frentzel.custodian.design

import android.app.Activity
import android.app.Application
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import android.widget.LinearLayout
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceFragmentCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.frentzel.custodian.FreshApplication
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.AboutActivity
import xyz.frentzel.custodian.activities.EntryActivity
import xyz.frentzel.custodian.activities.EntryEditActivity
import xyz.frentzel.custodian.activities.FileDatabaseSelectActivity
import xyz.frentzel.custodian.activities.GroupActivity
import xyz.frentzel.custodian.activities.IconPickerActivity
import xyz.frentzel.custodian.activities.KeyGeneratorActivity
import xyz.frentzel.custodian.activities.MainCredentialActivity
import xyz.frentzel.custodian.activities.dialogs.CheckDatabaseCredentialDialogFragment
import xyz.frentzel.custodian.activities.dialogs.DeleteNodesDialogFragment
import xyz.frentzel.custodian.activities.dialogs.GroupDialogFragment
import xyz.frentzel.custodian.activities.dialogs.GroupEditDialogFragment
import xyz.frentzel.custodian.activities.dialogs.MainCredentialDialogFragment
import xyz.frentzel.custodian.activities.dialogs.SetMainCredentialDialogFragment
import xyz.frentzel.custodian.activities.dialogs.SortDialogFragment
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.MainCredential
import xyz.frentzel.custodian.database.action.LoadDatabaseRunnable
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Attachment
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.Entry
import xyz.frentzel.custodian.database.element.Field
import xyz.frentzel.custodian.database.element.Group
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.database.element.security.ProtectedString
import xyz.frentzel.custodian.model.EditorFields.setOtpText
import xyz.frentzel.custodian.model.Passkey
import xyz.frentzel.custodian.model.PasskeyEntryFields.setPasskey
import xyz.frentzel.custodian.services.AttachmentFileNotificationService
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService
import xyz.frentzel.custodian.settings.SettingsActivity
import xyz.frentzel.custodian.utils.getBinaryDir

/**
 * Saves every screen and dialog as a PNG in `app/build/screenshots`, to review the design by eye.
 * Nothing is compared. Runs only with `-Pcustodian.screenshots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// 32: Robolectric lacks a package manager call that newer versions need
@Config(sdk = [32], qualifiers = "w411dp-h891dp-xhdpi")
class ScreenshotTest {

    @get:Rule val fresh = FreshApplication()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val database = ContextualDatabase.getInstance()
    private lateinit var email: Group
    private lateinit var example: Entry

    @Before
    fun onlyOnRequest() {
        assumeTrue(System.getProperty("custodian.screenshots") != null)
        // The system grants it at install, Robolectric does not
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
    }

    @After
    fun close() = database.clearAndClose(app.getBinaryDir())

    /** A database with a bit of everything, held by the service like in the app */
    private fun open() {
        val file = File(app.filesDir, "Personal.kdbx")
        val limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 1)
        Database().apply {
            createData("Personal", "Personal")
            saveData(File(app.cacheDir, "w.tmp"), { file.outputStream() }, MasterCredential("abc".toCharArray()), limits)
        }
        LoadDatabaseRunnable(app, database, Uri.fromFile(file), MainCredential("abc".toCharArray()),
            false, false, false, null).run()
        assertTrue(database.loaded)

        val root = database.rootGroup!!
        email = group("Email", root)
        group("Banking and insurance", root)
        group("Old accounts", email)
        example = entry("Example", "me@example.org", root) {
            url = "https://example.org"
            notes = "Main account"
            setPasskey(Passkey("me@example.org", "key".toCharArray(), "id", "user", "example.org", null, null))
            customFields.add(Field("Recovery code", ProtectedString(true, "1234".toCharArray())))
            customFields.add(Field("KP2A_URL", ProtectedString(false, "https://login.example.com")))
            setOtpText("JBSWY3DPEHPK3PXP")
            attachments = mutableListOf(attachment("recovery-codes.txt"))
        }
        entry("Library card", "", root)
        entry("A service with a very long name that needs two lines", "first.last@a-long-domain.example", root)
        entry("Mail", "me@example.org", email) { setOtpText("JBSWY3DPEHPK3PXP") }
        // Two earlier versions
        repeat(2) {
            val before = Entry(example, copyHistory = false)
            example.title = "Example"
            example.addEntryToHistory(before)
        }
        database.updateEntry(example)

        val service = Robolectric.buildService(DatabaseTaskNotificationService::class.java).create().get()
        DatabaseTaskNotificationService::class.java.getDeclaredField("mDatabase").apply { isAccessible = true }
            .set(service, database)
        bind(service)
        bind(Robolectric.buildService(AttachmentFileNotificationService::class.java).create().get())
    }

    private fun bind(service: Service) {
        val intent = Intent(app, service.javaClass)
        shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(
            intent, ComponentName(app, service.javaClass), service.onBind(intent))
    }

    private fun attachment(name: String): Attachment {
        val binary = database.buildNewBinaryAttachment()!!
        binary.getOutputDataStream(database.binaryCache).use { it.write(ByteArray(1500)) }
        return Attachment(name, binary)
    }

    private fun group(name: String, parent: Group): Group =
        database.createGroup()!!.apply { title = name }.also { database.addGroupTo(it, parent) }

    private fun entry(
        name: String,
        user: String,
        parent: Group,
        more: xyz.frentzel.custodian.model.EntryInfo.() -> Unit = {}
    ): Entry {
        val entry = database.createEntry()!!.also { database.addEntryTo(it, parent) }
        return database.updateEntry(entry, database.getEntryInfoFrom(entry, raw = true).apply {
            title = name
            username = user
            password = "correct horse".toCharArray()
            more()
        })
    }

    private fun idle() = repeat(30) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        Thread.sleep(10)
    }

    private fun <T : Activity> start(activity: Class<T>, extras: Intent.() -> Unit = {}): T {
        val screen = Robolectric.buildActivity(activity, Intent(app, activity).apply(extras)).setup().get()
        idle()
        bars(screen)
        idle()
        return screen
    }

    /** The bars of the system, which Robolectric doesn't have, and forgets at the next layout */
    private fun bars(screen: Activity) {
        screen.window.decorView.dispatchApplyWindowInsets(
            WindowInsets.Builder()
                .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 48, 0, 0))
                .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 48))
                .build()
        )
    }

    /** The screen with its dialogs and menus on top */
    private fun save(name: String, activity: Activity) {
        idle()
        bars(activity)
        idle()
        val screen = activity.window.decorView
        val bitmap = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        screen.draw(canvas)
        WindowInspector.getGlobalWindowViews().filter { it !== screen && it.isShown && it.width > 0 }.forEach {
            canvas.drawColor(Color.argb(120, 0, 0, 0))
            canvas.save()
            canvas.translate((screen.width - it.width) / 2f, (screen.height - it.height) / 2f)
            it.draw(canvas)
            canvas.restore()
        }
        val folder = File("build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun saveDialog(name: String, activity: FragmentActivity, dialog: DialogFragment) {
        dialog.show(activity.supportFragmentManager, name)
        idle()
        save("dialog-$name", activity)
        dialog.dismissAllowingStateLoss()
        idle()
    }

    @Test fun about() = save("about", start(AboutActivity::class.java))
    @Test fun files() = save("files", start(FileDatabaseSelectActivity::class.java))

    @Test
    fun unlock() {
        val file = File(app.filesDir, "Personal.kdbx").apply { writeText("x") }
        save("unlock", start(MainCredentialActivity::class.java) { putExtra("fileName", Uri.fromFile(file)) })
    }

    @Test
    fun unlockUnreachable() = save("unlock-unreachable", start(MainCredentialActivity::class.java) {
        putExtra("fileName", Uri.fromFile(File(app.filesDir, "gone.kdbx")))
    })

    @Test
    fun list() {
        open()
        val screen = start(GroupActivity::class.java)
        save("list", screen)
        screen.findViewById<View>(R.id.add_button).performClick()
        save("list-add", screen)
        screen.findViewById<View>(R.id.add_button).performClick()
        idle()
        screen.findViewById<DrawerLayout>(R.id.drawer_layout).open()
        save("drawer", screen)
        screen.findViewById<DrawerLayout>(R.id.drawer_layout).close()
        idle()

        saveDialog("sort", screen, SortDialogFragment.getInstance())
        saveDialog("group", screen, GroupDialogFragment.launch(database.getGroupInfoFrom(email)))
        saveDialog("group-edit", screen, GroupEditDialogFragment.update(database.getGroupInfoFrom(email)))
        saveDialog("delete", screen, DeleteNodesDialogFragment.getInstance(false))
        saveDialog("master-key", screen, SetMainCredentialDialogFragment.getInstance(false))
        saveDialog("other-key", screen, MainCredentialDialogFragment.getInstance(Uri.parse("content://files/other.kdbx")))
        saveDialog("check-key", screen, CheckDatabaseCredentialDialogFragment.getInstance())

        val rows = screen.findViewById<RecyclerView>(R.id.nodes_list)
        rows.getChildAt(0).findViewById<View>(R.id.node_container).performLongClick()
        rows.getChildAt(3).findViewById<View>(R.id.node_container).performClick()
        save("list-selection", screen)
    }

    @Test
    fun subgroup() {
        open()
        val screen = start(GroupActivity::class.java)
        val rows = screen.findViewById<RecyclerView>(R.id.nodes_list)
        rows.getChildAt(1).findViewById<View>(R.id.node_container).performClick()
        save("list-subgroup", screen)
    }

    @Test
    fun search() {
        open()
        val screen = start(GroupActivity::class.java)
        val menu = screen.findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar).menu
        menu.performIdentifierAction(R.id.menu_search, 0)
        idle()
        val field = screen.findViewById<androidx.appcompat.widget.SearchView>(R.id.search_view)
        field.setQuery("exam", false)
        save("search", screen)
        screen.findViewById<View>(R.id.search_expand).performClick()
        save("search-filters", screen)
        screen.findViewById<View>(R.id.search_expand).performClick()
        field.setQuery("nothing here", false)
        save("search-empty", screen)
    }

    @Test
    fun entry() {
        open()
        val screen = start(EntryActivity::class.java) { putExtra(EntryActivity.KEY_ENTRY, example.nodeId) }
        save("entry", screen)
        screen.findViewById<View>(R.id.entry_other_fields).performClick()
        screen.findViewById<androidx.core.widget.NestedScrollView>(R.id.entry_scroll).let {
            screen.findViewById<com.google.android.material.appbar.AppBarLayout>(R.id.app_bar).setExpanded(false, false)
            idle()
            it.scrollTo(0, 100_000)
        }
        save("entry-end", screen)
    }

    @Test
    fun oldVersion() {
        open()
        save("entry-old-version", start(EntryActivity::class.java) {
            putExtra(EntryActivity.KEY_ENTRY, example.nodeId)
            putExtra(EntryActivity.KEY_ENTRY_HISTORY_POSITION, 0)
        })
    }

    @Test
    fun editor() {
        open()
        val screen = start(EntryEditActivity::class.java) { putExtra("entry", example.nodeId) }
        save("editor", screen)
        screen.findViewById<View>(R.id.entry_edit_scroll).scrollTo(0, 100_000)
        save("editor-end", screen)
    }

    /** As Vault stores them, with a made-up post-quantum key of the real length */
    private fun entryWithKeyPair(): Entry {
        open()
        return entry("Backup key", "me", database.rootGroup!!) {
            password = CharArray(0)
            val public = "age1pq1" + "qpzry9x8gf2tvdw0s3jn54khce6mua7l".repeat(61)
            listOf("TYPE" to "age-pq", "PUBLIC" to public, "PRIVATE" to "AGE-SECRET-KEY-PQ-1EXAMPLE")
                .forEach { (name, value) -> customFields.add(Field("KEYPAIR_$name", ProtectedString(false, value))) }
        }
    }

    @Test
    fun keyPair() {
        val entry = entryWithKeyPair()
        save("key-pair", start(EntryActivity::class.java) { putExtra(EntryActivity.KEY_ENTRY, entry.nodeId) })
    }

    @Test
    fun keyPairEditor() {
        val entry = entryWithKeyPair()
        val editor = start(EntryEditActivity::class.java) { putExtra("entry", entry.nodeId) }
        save("key-pair-editor", editor)
        editor.findViewById<View>(R.id.entry_edit_key_pair_delete).performClick()
        save("dialog-key-pair-delete", editor)
    }

    @Test
    fun generator() = save("generator", start(KeyGeneratorActivity::class.java))

    @Test
    fun icons() {
        open()
        save("icons", start(IconPickerActivity::class.java))
    }

    @Test
    fun settings() {
        open()
        val screen = start(SettingsActivity::class.java)
        save("settings", screen)
        val fragment = screen.supportFragmentManager.fragments.first() as PreferenceFragmentCompat
        fragment.listView.scrollToPosition(fragment.listView.adapter!!.itemCount - 1)
        save("settings-end", screen)
        savePreferences(screen, fragment, "timeout" to R.string.app_timeout_key, "blocklist" to R.string.web_domain_blocklist_key)

        screen.showEncryption()
        save("encryption", screen)
        savePreferences(
            screen, screen.supportFragmentManager.fragments.first { it is PreferenceFragmentCompat } as PreferenceFragmentCompat,
            "cipher" to R.string.encryption_algorithm_key, "kdf" to R.string.key_derivation_function_key,
            "rounds" to R.string.transform_rounds_key, "memory" to R.string.memory_usage_key
        )
    }

    private fun savePreferences(screen: FragmentActivity, fragment: PreferenceFragmentCompat, vararg keys: Pair<String, Int>) {
        keys.forEach { (name, key) ->
            fragment.onDisplayPreferenceDialog(fragment.findPreference(app.getString(key))!!)
            idle()
            save("dialog-$name", screen)
            screen.supportFragmentManager.fragments.filterIsInstance<DialogFragment>().forEach { it.dismissAllowingStateLoss() }
            idle()
        }
    }

    /** The rows that Android shows under a login field */
    @Test
    fun autofill() {
        val screen = start(AboutActivity::class.java)
        val list = LinearLayout(screen).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 120, 24, 0)
        }
        listOf(
            R.layout.item_autofill_unlock, R.layout.item_autofill_unlock_web_domain, R.layout.item_autofill_unlock_app_id,
            R.layout.item_autofill_select_entry, R.layout.item_autofill_select_entry_web_domain, R.layout.item_autofill_entry
        ).forEach {
            LayoutInflater.from(screen).inflate(it, list)
            list.addView(View(screen), 1, 40)
        }
        mapOf(
            R.id.autofill_web_domain_text to "example.org",
            R.id.autofill_app_id_text to "org.example.app",
            R.id.autofill_entry_text to "Example (me@example.org)"
        ).forEach { (id, text) -> list.findViewById<android.widget.TextView>(id).text = text }
        screen.setContentView(list)
        save("autofill", screen)
    }
}

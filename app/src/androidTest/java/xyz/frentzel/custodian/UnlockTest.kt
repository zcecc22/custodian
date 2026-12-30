package xyz.frentzel.custodian

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import xyz.frentzel.custodian.database.crypto.kdf.Limits
import xyz.frentzel.custodian.database.element.Database
import xyz.frentzel.custodian.database.element.MasterCredential
import xyz.frentzel.custodian.utils.LOCK_ACTION
import xyz.frentzel.custodian.utils.sendInternalBroadcast

/** The way through the app on a real Android: unlock a database, see its entry, lock it. */
class UnlockTest : DeviceTest() {

    @Test
    fun savedDatabaseOpens() {
        val opened = Database().apply {
            loadData(
                databaseStream = newDatabase({ title = TITLE }).inputStream(),
                masterCredential = MasterCredential(PASSWORD.toCharArray()),
                readOnly = false,
                allowUserVerification = false,
                cacheDirectory = app.cacheDir,
                limits = Limits(isMemorySufficient = { _, _ -> true }, parallelism = 2),
                fixDuplicateUUID = false,
                progressTaskUpdater = null
            )
        }
        assertEquals(listOf(TITLE), opened.rootGroup!!.getChildEntries().map { it.title })
    }

    @Test
    fun unlockAndLock() {
        val file = newDatabase({ title = TITLE })
        val group = unlock(file)
        waitFor("the entry in the list") {
            onMain { texts(group.window.decorView).takeIf { TITLE in it } }
        }

        onMain { app.sendInternalBroadcast(LOCK_ACTION) }
        waitFor("the database to close") { true.takeIf { onMain { group.isFinishing || group.isDestroyed } } }
    }

    @Test
    fun systemServicesAreOffered() {
        val services = { action: String ->
            app.packageManager.queryIntentServices(Intent(action).setPackage(app.packageName), 0)
        }
        assertEquals(1, services("android.service.autofill.AutofillService").size)
        assertEquals(1, services("android.service.credentials.CredentialProviderService").size)
        assertNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
    }

    private companion object {
        const val TITLE = "An entry to find"
    }
}

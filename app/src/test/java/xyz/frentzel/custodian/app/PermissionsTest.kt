package xyz.frentzel.custodian.app

import android.app.Application
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionsTest {

    /** The merged manifest, so a library can't add network access unnoticed. */
    @Test
    fun `the app asks for these permissions and no others`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val permissions = app.packageManager
            .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
            .map { it.removePrefix("android.permission.").removePrefix("${app.packageName}.") }
        assertEquals(
            listOf(
                "DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
                "FOREGROUND_SERVICE",
                "FOREGROUND_SERVICE_DATA_SYNC",
                "FOREGROUND_SERVICE_SPECIAL_USE",
                "POST_NOTIFICATIONS",
                "SCHEDULE_EXACT_ALARM",
                "USE_BIOMETRIC",
            ),
            permissions.sorted()
        )
    }
}

package xyz.frentzel.custodian.settings

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.hardware.biometrics.BiometricManager
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.dialogs.SetMainCredentialDialogFragment
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.createDatabaseFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.registerCreateDatabaseFile
import xyz.frentzel.custodian.activities.legacy.SecureActivity
import xyz.frentzel.custodian.app.database.FileDatabaseHistoryAction
import xyz.frentzel.custodian.app.database.PreviousVersion
import xyz.frentzel.custodian.biometric.DeviceUnlockManager
import xyz.frentzel.custodian.credentialprovider.autofill.isCredentialProviderActivated
import xyz.frentzel.custodian.credentialprovider.autofill.CustodianAutofillService.Companion.showAutofillDeviceSettings
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.settings.preferencedialogfragment.AutofillBlocklistAppIdPreferenceDialogFragmentCompat
import xyz.frentzel.custodian.settings.preferencedialogfragment.AutofillBlocklistWebDomainPreferenceDialogFragmentCompat
import xyz.frentzel.custodian.settings.preferencedialogfragment.DurationDialogFragmentCompat
import xyz.frentzel.custodian.settings.preferencedialogfragment.PrivilegedAppsPreferenceDialogFragmentCompat
import xyz.frentzel.custodian.utils.getUriOutputStream
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** All settings on one page, but for the encryption */
class SettingsFragment : BaseSettingsFragment() {

    private val previousVersionLauncher = registerCreateDatabaseFile { uri ->
        uri?.let { savePreviousVersion(it) }
    }

    /** The app keeps it in its own storage. A copy elsewhere can be opened as the database. */
    private fun savePreviousVersion(uri: Uri) {
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val output = context.contentResolver.getUriOutputStream(uri)
                        ?: throw IOException("The file can't be written")
                    output.use { PreviousVersion.file(context).inputStream().use { input -> input.copyTo(it) } }
                }.onFailure { Log.e(TAG, "Unable to save the previous version", it) }.isSuccess
            }
            Toast.makeText(
                context,
                if (saved) R.string.save_success else R.string.error_save_database,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        // Only the system can change it
        preference<Preference>(R.string.settings_credential_provider_enable_key)
            .setOnPreferenceChangeListener { _, _ ->
                requireContext().showAutofillDeviceSettings()
                false
            }
        preference<Preference>(R.string.privileged_apps_key).isVisible =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

        preference<Preference>(R.string.device_unlock_enable_key).apply {
            val status = DeviceUnlockManager.canAuthenticate(requireContext())
            isVisible = status != BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE
            setOnPreferenceChangeListener { _, enabled ->
                if (enabled == false)
                    DeviceUnlockManager.deleteAllEntryKeysInKeystoreForBiometric(requireContext())
                true
            }
        }

        preference<Preference>(R.string.database_file_key).setOnPreferenceClickListener {
            (activity as? SettingsActivity)?.chooseDatabaseFile()
            true
        }
        preference<Preference>(R.string.previous_version_key).setOnPreferenceClickListener {
            requireActivity().createDatabaseFile(previousVersionLauncher, addCurrentDateToName = true, extension = ".kdbx")
            true
        }
        preference<Preference>(R.string.recycle_bin_enable_key)
            .setOnPreferenceChangeListener { _, enabled ->
                database?.let {
                    it.enableRecycleBin(enabled as Boolean, getString(R.string.recycle_bin))
                    databaseViewModel.saveDatabase(true)
                    SecureActivity.databaseSettingChanged = true
                }
                true
            }
        preference<Preference>(R.string.settings_database_change_credentials_key)
            .setOnPreferenceClickListener {
                requestChange(it.key)
                true
            }
        preference<Preference>(R.string.settings_database_security_key).setOnPreferenceClickListener {
            (activity as? SettingsActivity)?.showEncryption()
            true
        }
    }

    override fun showDatabase(database: ContextualDatabase?) {
        val writable = database != null && !database.isReadOnly
        preference<SwitchPreferenceCompat>(R.string.recycle_bin_enable_key).apply {
            isVisible = database != null && database.allowConfigurableRecycleBin
            isEnabled = writable
            isChecked = database?.isRecycleBinEnabled == true
        }
        preference<Preference>(R.string.settings_database_change_credentials_key).apply {
            isVisible = database != null
            isEnabled = writable
        }
        preference<Preference>(R.string.settings_database_security_key).apply {
            isVisible = database != null
            isEnabled = writable
        }
    }

    override fun onChangeAllowed(database: ContextualDatabase, key: String) {
        if (key == getString(R.string.settings_database_change_credentials_key)) {
            SetMainCredentialDialogFragment
                .getInstance(database.allowNoMasterKey)
                .show(parentFragmentManager, "passwordDialog")
        }
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        when (val key = preference.key) {
            getString(R.string.app_timeout_key),
            getString(R.string.clipboard_timeout_key) ->
                showPreferenceDialog(DurationDialogFragmentCompat.newInstance(key))
            getString(R.string.privileged_apps_key) ->
                showPreferenceDialog(PrivilegedAppsPreferenceDialogFragmentCompat.newInstance(key))
            getString(R.string.application_id_blocklist_key) ->
                showPreferenceDialog(AutofillBlocklistAppIdPreferenceDialogFragmentCompat.newInstance(key))
            getString(R.string.web_domain_blocklist_key) ->
                showPreferenceDialog(AutofillBlocklistWebDomainPreferenceDialogFragmentCompat.newInstance(key))
            else -> super.onDisplayPreferenceDialog(preference)
        }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().setTitle(R.string.settings)
        // Back from the settings of the system
        preference<SwitchPreferenceCompat>(R.string.settings_credential_provider_enable_key)
            .isChecked = requireContext().isCredentialProviderActivated()

        val previousVersion = PreviousVersion.file(requireContext())
        preference<Preference>(R.string.previous_version_key).apply {
            isVisible = previousVersion.exists()
            summary = getString(
                R.string.previous_version_summary,
                DateFormat.getDateTimeInstance().format(Date(previousVersion.lastModified()))
            )
        }

        PreferencesUtil.getDatabaseUri(requireContext())?.let { databaseUri ->
            FileDatabaseHistoryAction.getInstance(requireContext().applicationContext)
                .getDatabaseFile(databaseUri) { file ->
                    findPreference<Preference>(R.string.database_file_key.let { id ->
                        if (isAdded) getString(id) else ""
                    })?.summary = if (file.exists) "${file.name}\n${databaseUri.authority ?: databaseUri.path}"
                        else getString(R.string.database_file_unreachable)
                }
        }
    }

    private companion object {
        private const val TAG = "SettingsFragment"
    }
}

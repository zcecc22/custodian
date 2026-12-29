package xyz.frentzel.custodian.settings

import android.os.Bundle
import androidx.preference.Preference
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.crypto.EncryptionAlgorithm
import xyz.frentzel.custodian.database.crypto.kdf.KdfEngine
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.getLongElements
import xyz.frentzel.custodian.services.DatabaseTaskNotificationService.Companion.getSerializableElements
import xyz.frentzel.custodian.settings.preferencedialogfragment.DatabaseEncryptionAlgorithmPreferenceDialogFragmentCompat
import xyz.frentzel.custodian.settings.preferencedialogfragment.DatabaseKeyDerivationPreferenceDialogFragmentCompat
import xyz.frentzel.custodian.settings.preferencedialogfragment.DatabaseMemoryUsagePreferenceDialogFragmentCompat
import xyz.frentzel.custodian.settings.preferencedialogfragment.DatabaseParallelismPreferenceDialogFragmentCompat
import xyz.frentzel.custodian.settings.preferencedialogfragment.DatabaseRoundsPreferenceDialogFragmentCompat
import xyz.frentzel.custodian.tasks.ActionRunnable

/** The cipher and the key derivation of the open database */
class EncryptionSettingsFragment : BaseSettingsFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences_encryption, rootKey)
    }

    override fun showDatabase(database: ContextualDatabase?) {
        preferenceScreen.isEnabled = database != null && !database.isReadOnly
        if (database == null) return
        val kdf = database.kdfEngine
        fun show(keyId: Int, value: Any?) {
            preference<Preference>(keyId).summary = value?.toString()
        }
        show(R.string.encryption_algorithm_key, database.getEncryptionAlgorithmName())
        show(R.string.key_derivation_function_key, kdf)
        show(R.string.transform_rounds_key, kdf?.getKeyRounds())
        show(R.string.memory_usage_key, kdf?.getMemoryUsage())
        show(R.string.parallelism_key, kdf?.getParallelism())
    }

    override fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    ) {
        val data = result.data
        if (result.isSuccess || data == null) return
        when (actionTask) {
            DatabaseTaskNotificationService.ACTION_DATABASE_UPDATE_ENCRYPTION_TASK ->
                data.getSerializableElements<EncryptionAlgorithm> { old, _ -> database.encryptionAlgorithm = old }
            DatabaseTaskNotificationService.ACTION_DATABASE_UPDATE_KEY_DERIVATION_TASK ->
                data.getSerializableElements<KdfEngine> { old, _ -> database.kdfEngine = old }
            DatabaseTaskNotificationService.ACTION_DATABASE_UPDATE_ITERATIONS_TASK ->
                data.getLongElements { old, _ -> database.kdfEngine?.setKeyRounds(old.toULong()) }
            DatabaseTaskNotificationService.ACTION_DATABASE_UPDATE_MEMORY_USAGE_TASK ->
                data.getLongElements { old, _ -> database.kdfEngine?.setMemoryUsage(old.toULong()) }
            DatabaseTaskNotificationService.ACTION_DATABASE_UPDATE_PARALLELISM_TASK ->
                data.getLongElements { old, _ -> database.kdfEngine?.setParallelism(old) }
        }
    }

    override fun onDisplayPreferenceDialog(preference: Preference) = requestChange(preference.key)

    override fun onChangeAllowed(database: ContextualDatabase, key: String) {
        when (key) {
            getString(R.string.encryption_algorithm_key) ->
                DatabaseEncryptionAlgorithmPreferenceDialogFragmentCompat.newInstance(key)
            getString(R.string.key_derivation_function_key) ->
                DatabaseKeyDerivationPreferenceDialogFragmentCompat.newInstance(key)
            getString(R.string.transform_rounds_key) ->
                DatabaseRoundsPreferenceDialogFragmentCompat.newInstance(key)
            getString(R.string.memory_usage_key) ->
                DatabaseMemoryUsagePreferenceDialogFragmentCompat.newInstance(key)
            getString(R.string.parallelism_key) ->
                DatabaseParallelismPreferenceDialogFragmentCompat.newInstance(key)
            else -> null
        }?.let { showPreferenceDialog(it) }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().setTitle(R.string.encryption)
    }
}

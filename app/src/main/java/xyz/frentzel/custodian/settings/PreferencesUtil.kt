/*
 * Copyright 2019 Jeremy Jamet / Kunzisoft.
 *
 * This file is part of KeePassDX.
 *
 *  KeePassDX is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  KeePassDX is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with KeePassDX.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package xyz.frentzel.custodian.settings

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import androidx.core.net.toUri
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import xyz.frentzel.custodian.BuildConfig
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.element.SortNodeEnum
import xyz.frentzel.custodian.database.search.SearchParameters
import xyz.frentzel.custodian.timeout.TimeoutHelper
import xyz.frentzel.custodian.timeout.TimeoutHelper.NEVER

object PreferencesUtil {

    /** The one database of the app, null before the first one is unlocked or created */
    fun getDatabaseUri(context: Context): Uri? {
        return PreferenceManager.getDefaultSharedPreferences(context)
            .getString(context.getString(R.string.default_database_path_key), null)
            ?.takeIf { it.isNotEmpty() }
            ?.toUri()
    }

    fun setDatabaseUri(context: Context, databaseUri: Uri) {
        PreferenceManager.getDefaultSharedPreferences(context).edit {
            putString(context.getString(R.string.default_database_path_key), databaseUri.toString())
        }
    }

    fun isDeviceUnlockEnable(context: Context): Boolean {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(
            context.getString(R.string.device_unlock_enable_key),
            context.resources.getBoolean(R.bool.device_unlock_enable_default)
        )
    }

    fun saveNodeSort(
        context: Context,
        sortNodeEnum: SortNodeEnum?,
        sortNodeParameters: SortNodeEnum.SortNodeParameters?
    ) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs?.edit()?.apply {
            sortNodeEnum?.let {
                putString(context.getString(R.string.sort_node_key), sortNodeEnum.name)
            }
            sortNodeParameters?.let {
                putBoolean(
                    context.getString(R.string.sort_ascending_key),
                    sortNodeParameters.ascending
                )
                putBoolean(
                    context.getString(R.string.sort_group_before_key),
                    sortNodeParameters.groupsBefore
                )
                putBoolean(
                    context.getString(R.string.sort_recycle_bin_bottom_key),
                    sortNodeParameters.recycleBinBottom
                )
            }
            apply()
        }
    }

    fun getDefaultPasswordLength(context: Context): Int {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getInt(context.getString(R.string.password_generator_length_key),
            context.resources.getInteger(R.integer.password_generator_length_default))
    }

    fun setDefaultPasswordLength(context: Context, passwordLength: Int) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            putInt(
                context.getString(R.string.password_generator_length_key),
                passwordLength
            )
            apply()
        }
    }

    fun getDefaultPasswordOptions(context: Context): Set<String> {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getStringSet(context.getString(R.string.password_generator_options_key),
            HashSet(listOf(*context.resources
                .getStringArray(R.array.list_password_generator_options_default_values)))) ?: setOf()
    }

    fun setDefaultPasswordOptions(context: Context, passwordOptionsSet: Set<String>) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            putStringSet(
                context.getString(R.string.password_generator_options_key),
                passwordOptionsSet
            )
            apply()
        }
    }

    fun getDefaultPasswordConsiderChars(context: Context): String {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getString(context.getString(R.string.password_generator_consider_chars_key),
            context.getString(R.string.password_generator_consider_chars_default)) ?: ""
    }

    fun setDefaultPasswordConsiderChars(context: Context, considerChars: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            putString(
                context.getString(R.string.password_generator_consider_chars_key),
                considerChars
            )
            apply()
        }
    }

    fun getDefaultPasswordIgnoreChars(context: Context): String {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getString(context.getString(R.string.password_generator_ignore_chars_key),
            context.getString(R.string.password_generator_ignore_chars_default)) ?: ""
    }

    fun setDefaultPasswordIgnoreChars(context: Context, ignoreChars: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            putString(
                context.getString(R.string.password_generator_ignore_chars_key),
                ignoreChars
            )
            apply()
        }
    }

    fun getDefaultSearchParameters(context: Context): SearchParameters {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return SearchParameters().apply {
            caseSensitive = prefs.getBoolean(context.getString(R.string.search_option_case_sensitive_key),
                context.resources.getBoolean(R.bool.search_option_case_sensitive_default))
            isRegex = prefs.getBoolean(context.getString(R.string.search_option_regex_key),
                context.resources.getBoolean(R.bool.search_option_regex_default))
            searchInTitles = prefs.getBoolean(context.getString(R.string.search_option_title_key),
                context.resources.getBoolean(R.bool.search_option_title_default))
            searchInUsernames = prefs.getBoolean(context.getString(R.string.search_option_username_key),
                context.resources.getBoolean(R.bool.search_option_username_default))
            searchInPasswords = prefs.getBoolean(context.getString(R.string.search_option_password_key),
                context.resources.getBoolean(R.bool.search_option_password_default))
            searchInAppIds = prefs.getBoolean(context.getString(R.string.search_option_application_id_key),
                context.resources.getBoolean(R.bool.search_option_application_id_default))
            searchInUrls = prefs.getBoolean(context.getString(R.string.search_option_url_key),
                context.resources.getBoolean(R.bool.search_option_url_default))
            searchInExpired = prefs.getBoolean(context.getString(R.string.search_option_expired_key),
                context.resources.getBoolean(R.bool.search_option_expired_default))
            searchInNotes = prefs.getBoolean(context.getString(R.string.search_option_note_key),
                context.resources.getBoolean(R.bool.search_option_note_default))
            searchInOTP = prefs.getBoolean(context.getString(R.string.search_option_otp_key),
                context.resources.getBoolean(R.bool.search_option_otp_default))
            searchInOther = prefs.getBoolean(context.getString(R.string.search_option_other_key),
                context.resources.getBoolean(R.bool.search_option_other_default))
            searchInUUIDs = prefs.getBoolean(context.getString(R.string.search_option_uuid_key),
                context.resources.getBoolean(R.bool.search_option_uuid_default))
            searchInTags = prefs.getBoolean(context.getString(R.string.search_option_tag_key),
                context.resources.getBoolean(R.bool.search_option_tag_default))
            tagsToSearch = prefs.getStringSet(context.getString(R.string.search_option_selected_tags_key),
                HashSet())?.toList() ?: emptyList()
            searchInCurrentGroup = prefs.getBoolean(context.getString(R.string.search_option_current_group_key),
                context.resources.getBoolean(R.bool.search_option_current_group_default))
            searchInSearchableGroup = prefs.getBoolean(context.getString(R.string.search_option_searchable_group_key),
                context.resources.getBoolean(R.bool.search_option_searchable_group_default))
            searchInRecycleBin = prefs.getBoolean(context.getString(R.string.search_option_recycle_bin_key),
                context.resources.getBoolean(R.bool.search_option_recycle_bin_default))
            searchInTemplates = prefs.getBoolean(context.getString(R.string.search_option_templates_key),
                context.resources.getBoolean(R.bool.search_option_templates_default))
        }
    }

    fun setDefaultSearchParameters(context: Context, searchParameters: SearchParameters) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            putBoolean(context.getString(R.string.search_option_case_sensitive_key),
                searchParameters.caseSensitive)
            putBoolean(context.getString(R.string.search_option_regex_key),
                searchParameters.isRegex)
            putBoolean(context.getString(R.string.search_option_title_key),
                searchParameters.searchInTitles)
            putBoolean(context.getString(R.string.search_option_username_key),
                searchParameters.searchInUsernames)
            putBoolean(context.getString(R.string.search_option_password_key),
                searchParameters.searchInPasswords)
            putBoolean(context.getString(R.string.search_option_application_id_key),
                searchParameters.searchInAppIds)
            putBoolean(context.getString(R.string.search_option_url_key),
                searchParameters.searchInUrls)
            putBoolean(context.getString(R.string.search_option_expired_key),
                searchParameters.searchInExpired)
            putBoolean(context.getString(R.string.search_option_note_key),
                searchParameters.searchInNotes)
            putBoolean(context.getString(R.string.search_option_otp_key),
                searchParameters.searchInOTP)
            putBoolean(context.getString(R.string.search_option_other_key),
                searchParameters.searchInOther)
            putBoolean(context.getString(R.string.search_option_uuid_key),
                searchParameters.searchInUUIDs)
            putBoolean(context.getString(R.string.search_option_tag_key),
                searchParameters.searchInTags)
            putStringSet(context.getString(R.string.search_option_selected_tags_key),
                searchParameters.tagsToSearch.toSet())
            putBoolean(context.getString(R.string.search_option_current_group_key),
                searchParameters.searchInCurrentGroup)
            putBoolean(context.getString(R.string.search_option_searchable_group_key),
                searchParameters.searchInSearchableGroup)
            putBoolean(context.getString(R.string.search_option_recycle_bin_key),
                searchParameters.searchInRecycleBin)
            putBoolean(context.getString(R.string.search_option_templates_key),
                searchParameters.searchInTemplates)
            apply()
        }
    }

    /**
     * Save current time, can be retrieved with `getTimeSaved()`
     */
    fun saveCurrentTime(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            putLong(context.getString(R.string.timeout_backup_key), System.currentTimeMillis())
            apply()
        }
    }

    /**
     * Time previously saved in milliseconds (commonly used to compare with current time and check timeout)
     */
    fun getTimeSaved(context: Context): Long {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getLong(context.getString(R.string.timeout_backup_key), NEVER)
    }

    /**
     * App timeout selected in milliseconds
     */
    fun getAppTimeout(context: Context): Long {
        return try {
            val timeout = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(context.getString(R.string.app_timeout_key),
                context.getString(R.string.timeout_default)
                )?.toLong() ?: TimeoutHelper.DEFAULT_TIMEOUT
            if (timeout <= NEVER) NEVER else timeout
        } catch (_: NumberFormatException) {
            TimeoutHelper.DEFAULT_TIMEOUT
        }
    }

    fun getClipboardTimeout(context: Context): Long {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getString(context.getString(R.string.clipboard_timeout_key),
            context.getString(R.string.clipboard_timeout_default))?.toLong()
            ?: TimeoutHelper.DEFAULT_TIMEOUT
    }

    fun isLockDatabaseWhenScreenShutOffEnable(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(context.getString(R.string.lock_database_screen_off_key),
            context.resources.getBoolean(R.bool.lock_database_screen_off_default))
    }

    fun getListSort(context: Context): SortNodeEnum {
        try {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            prefs.getString(context.getString(R.string.sort_node_key),
                SortNodeEnum.DB.name)?.let {
                return SortNodeEnum.valueOf(it)
            }
        } catch (_: Exception) {}
        return SortNodeEnum.DB
    }

    fun getGroupsBeforeSort(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(context.getString(R.string.sort_group_before_key),
            context.resources.getBoolean(R.bool.sort_group_before_default))
    }

    fun getAscendingSort(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(context.getString(R.string.sort_ascending_key),
            context.resources.getBoolean(R.bool.sort_ascending_default))
    }

    fun getRecycleBinBottomSort(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(context.getString(R.string.sort_recycle_bin_bottom_key),
            context.resources.getBoolean(R.bool.sort_recycle_bin_bottom_default))
    }

    /**
     * Not in UI, corresponds to the last time the read only setting was changed in a database
     */
    fun isReadOnlyEnabledByDefault(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(context.getString(R.string.read_only_key),
            context.resources.getBoolean(R.bool.read_only_default))
    }

    fun setReadOnlyEnabledByDefault(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit {
            putBoolean(context.getString(R.string.read_only_key), enabled)
        }
    }

    /**
     * Not in UI, corresponds to the last time the UV setting was changed in a database
     */
    fun isUserVerificationModeEnabledByDefault(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(context.getString(R.string.user_verification_mode_key),
            context.resources.getBoolean(R.bool.user_verification_mode_default))
    }

    fun setUserVerificationModeEnabledByDefault(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit {
            putBoolean(context.getString(R.string.user_verification_mode_key), enabled)
        }
    }

    /**
     * Retrieve the default Blocklist for application ID, including the current app
     */
    fun getDefaultApplicationIdBlocklist(resources: Resources?): Set<String> {
        return resources?.getStringArray(R.array.autofill_application_id_blocklist_default)
            ?.toMutableSet()?.apply {
                add(BuildConfig.APPLICATION_ID)
            } ?: emptySet()
    }

    fun applicationIdBlocklist(context: Context): Set<String> {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getStringSet(context.getString(R.string.application_id_blocklist_key),
            getDefaultApplicationIdBlocklist(context.resources))
            ?: emptySet()
    }

    /**
     * Retrieve the default Blocklist for web domain, including localhost
     */
    fun getDefaultWebDomainBlocklist(resources: Resources?): Set<String> {
        return resources?.getStringArray(R.array.autofill_web_domain_blocklist_default)
            ?.toMutableSet() ?: emptySet()
    }

    fun webDomainBlocklist(context: Context): Set<String> {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getStringSet(context.getString(R.string.web_domain_blocklist_key),
            getDefaultWebDomainBlocklist(context.resources))
            ?: emptySet()
    }

    fun addApplicationIdToBlocklist(context: Context, applicationId: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val setItems: MutableSet<String> = applicationIdBlocklist(context).toMutableSet()
        setItems.add(applicationId)
        prefs.edit {
            putStringSet(
                context.getString(R.string.application_id_blocklist_key),
                setItems
            )
        }
    }

    fun addWebDomainToBlocklist(context: Context, webDomain: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val setItems: MutableSet<String> = webDomainBlocklist(context).toMutableSet()
        setItems.add(webDomain)
        prefs.edit {
            putStringSet(context.getString(R.string.web_domain_blocklist_key), setItems)
        }
    }

}

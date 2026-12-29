/*
 * Copyright 2021 Jeremy Jamet / Kunzisoft.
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
package xyz.frentzel.custodian.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.element.Attachment
import xyz.frentzel.custodian.database.element.EntryId
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.FieldProtection
import xyz.frentzel.custodian.otp.OtpElement
import xyz.frentzel.custodian.otp.OtpType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


/**
 * ViewModel for managing entry data and state.
 */
class EntryViewModel(application: Application): AndroidViewModel(application) {

    private var mDatabase: ContextualDatabase? = null
    var mainEntryId: EntryId? = null
        private set
    var historyPosition: Int = -1
        private set
    var entryIsHistory: Boolean = false
        private set
    private var mEntryInfo: EntryInfo? = null


    private val _entryUIState = MutableStateFlow(EntryViewState())
    val entryUIState: StateFlow<EntryViewState> = _entryUIState.asStateFlow()

    private val _entryEvents = MutableSharedFlow<EntryEvent>(replay = 0)
    val entryEvents: SharedFlow<EntryEvent> = _entryEvents.asSharedFlow()

    private val _onTotpProgressUpdated = MutableStateFlow<TotpProgress?>(null)
    val onTotpProgressUpdated: StateFlow<TotpProgress?> = _onTotpProgressUpdated.asStateFlow()

    private val _onFieldProtectionUpdated = MutableSharedFlow<FieldProtection>(replay = 0)
    val onFieldProtectionUpdated: SharedFlow<FieldProtection> = _onFieldProtectionUpdated.asSharedFlow()

    fun loadDatabase(database: ContextualDatabase?) {
        this.mDatabase = database
        loadEntry(mainEntryId, historyPosition)
    }

    fun loadEntry(
        mainEntryId: EntryId?,
        historyPosition: Int = -1,
    ) {
        this.mainEntryId = mainEntryId
        this.historyPosition = historyPosition
        _onTotpProgressUpdated.value = null

        viewModelScope.launch {
            mDatabase?.let { database ->
                _entryUIState.update { entryState ->
                    entryState.copy(loaded = false)
                }
                if (mainEntryId != null) {
                    withContext(Dispatchers.IO) {
                        database.getEntryById(mainEntryId)?.let { mainEntry ->
                            val isHistory = historyPosition > -1
                            val currentEntry = if (isHistory) {
                                mainEntry.getHistory()[historyPosition]
                            } else {
                                mainEntry
                            }
                            val entryInfo = database.getEntryInfoFrom(currentEntry)
                            this@EntryViewModel.mEntryInfo = entryInfo
                            this@EntryViewModel.entryIsHistory = isHistory

                            withContext(Dispatchers.Main) {
                                _entryEvents.emit(EntryEvent.EntryLoaded(entryInfo))

                                // To show Entry UI
                                _entryUIState.update {
                                    it.copy(
                                        loaded = true,
                                        entryInfo = entryInfo,
                                        isReadOnly = database.isReadOnly,
                                        showFloatingActionButton = !isHistory,
                                        showHistoryView = isHistory,
                                        entryHistory = if (!isHistory)
                                            database.getHistoryEntryInfoFrom(mainEntryId) ?: listOf()
                                        else listOf()
                                    )
                                }
                            }
                        } ?: run {
                            withContext(Dispatchers.Main) {
                                _entryEvents.emit(EntryEvent.Close)
                            }
                        }
                    }
                }
            }
        }
    }

    fun updateProtectionField(fieldProtection: FieldProtection, isRevealed: Boolean) {
        fieldProtection.isRevealed = isRevealed
        viewModelScope.launch {
            _onFieldProtectionUpdated.emit(fieldProtection)
        }
    }

    fun requestChangeFieldProtection(fieldProtection: FieldProtection) {
        viewModelScope.launch {
            _entryEvents.emit(EntryEvent.ChangeFieldProtectionRequested(fieldProtection))
        }
    }

    fun requestCopyField(fieldProtection: FieldProtection) {
        viewModelScope.launch {
            _entryEvents.emit(EntryEvent.RequestCopyProtectedField(fieldProtection))
        }
    }

    fun onOtpElementUpdated(otpElement: OtpElement?) {
        val totpProgress: TotpProgress? = when (otpElement?.type) {
            // Refresh view if TOTP
            OtpType.TOTP -> {
                val max = 100
                TotpProgress(
                    max = max,
                    progress = max * otpElement.secondsRemaining / otpElement.period
                )
            }
            else -> null
        }
        _onTotpProgressUpdated.value = totpProgress
    }

    fun onAttachmentSelected(attachment: Attachment) {
        viewModelScope.launch {
            _entryEvents.emit(EntryEvent.AttachmentSelected(attachment))
        }
    }

    fun onHistorySelected(item: EntryInfo, position: Int) {
        viewModelScope.launch {
            _entryEvents.emit(EntryEvent.HistorySelected(EntryHistory(item.nodeId, item, position)))
        }
    }

    fun onSectionSelected(section: EntrySection) {
        viewModelScope.launch {
            _entryEvents.emit(EntryEvent.SectionSelected(section))
        }
    }

    fun entryHistoryActionsAllowed(): Boolean = entryUIState.value.loaded && entryIsHistory && mDatabase?.isReadOnly == false

    fun databaseActionsAllowed(): Boolean = entryUIState.value.loaded
    fun databaseInfoExists(): Boolean = mDatabase?.snapFileDatabaseInfo?.exists != false
    fun saveDatabaseActionAllowed(): Boolean = !entryIsHistory && mDatabase?.isReadOnly == false && databaseInfoExists()
    fun mergeDatabaseActionAllowed(): Boolean = !entryIsHistory && saveDatabaseActionAllowed() && mDatabase?.isMergeDataAllowed() == true && databaseInfoExists()
    fun reloadDatabaseActionAllowed(): Boolean = !entryIsHistory && databaseInfoExists()

            /**
     * Sealed class for entry events.
     */
    sealed class EntryEvent {
        data class EntryLoaded(
            val entryInfo: EntryInfo,
        ) : EntryEvent()

        data class RequestCopyProtectedField(
            val fieldProtection: FieldProtection,
        ) : EntryEvent()

        data class ChangeFieldProtectionRequested(
            val fieldProtection: FieldProtection,
        ) : EntryEvent()

        data class AttachmentSelected(
            val attachment: Attachment,
        ) : EntryEvent()

        data class HistorySelected(
            val entryHistory: EntryHistory,
        ) : EntryEvent()

        data class SectionSelected(
            val section: EntrySection,
        ) : EntryEvent()

        object Close : EntryEvent()
    }

    /**
     * Custom data class to manage entry history.
     */
    data class EntryHistory(
        var nodeId: EntryId,
        var entryInfo: EntryInfo,
        var historyPosition: Int = -1
    )

    /**
     * Enum for entry sections.
     */
    enum class EntrySection(var position: Int) {
        MAIN(0), ADVANCED(1);

        companion object {
            fun getEntrySectionByPosition(position: Int): EntrySection {
                return if (position == 1) ADVANCED else MAIN
            }
        }
    }

    /**
     * Data class for entry view state.
     */
    data class EntryViewState(
        val loaded: Boolean = false,
        val entryInfo: EntryInfo? = null,
        val isReadOnly: Boolean = true,
        val showFloatingActionButton: Boolean = false,
        val showHistoryView: Boolean = false,
        val entryHistory: List<EntryInfo> = listOf(),
    )

    data class TotpProgress(
        val max: Int,
        val progress: Int
    )

    companion object {
        private val TAG = EntryViewModel::class.java.name
    }
}
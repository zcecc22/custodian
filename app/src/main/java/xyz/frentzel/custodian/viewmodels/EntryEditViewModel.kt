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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.database.element.EntryId
import xyz.frentzel.custodian.database.element.GroupId
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.RegisterInfo

/**
 * ViewModel for editing an entry.
 */
class EntryEditViewModel : ViewModel() {

    private var mDatabase: ContextualDatabase? = null
    private var mEntryId: EntryId? = null
    private var mParentId: GroupId? = null
    private var mRegisterInfo: RegisterInfo? = null

    // To show dialog only one time
    private var backPressedAlreadyApproved = false

    // Useful to not relaunch a current action
    private var actionLocked: Boolean = false

    private var mInitialEntryInfo: EntryInfo? = null
    private var mEntryToEdit: EntryInfo? = null

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _entryEditEvents = MutableSharedFlow<EntryEditEvent>(replay = 0)
    val entryEditEvents: SharedFlow<EntryEditEvent> = _entryEditEvents.asSharedFlow()

    private val _onEntryValidationRequested = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val onEntryValidationRequested: SharedFlow<Unit> = _onEntryValidationRequested.asSharedFlow()

    fun onDatabaseLoaded(database: ContextualDatabase) {
        mDatabase = database
        loadEntry(mEntryId, mParentId, mRegisterInfo)
    }

    /**
     * Load the entry [entryId] to update it, or prepare a new one in the group [parentId]
     */
    fun loadEntry(
        entryId: EntryId?,
        parentId: GroupId?,
        registerInfo: RegisterInfo?
    ) {
        mEntryId = entryId
        mParentId = parentId
        mRegisterInfo = registerInfo
        // Only the first time, to keep the changes
        if (mInitialEntryInfo != null)
            return
        val database = mDatabase ?: return

        viewModelScope.launch {
            var overwritten = false
            val entryInfo = withContext(Dispatchers.IO) {
                entryId?.let {
                    database.buildEntryInfoFrom(entryId = it, registerInfo = registerInfo) {
                        overwritten = true
                    }
                } ?: parentId?.let {
                    database.buildNewEntryInfo(parentId = it, registerInfo = registerInfo)
                }
            }
            if (entryInfo != null && mInitialEntryInfo == null) {
                mInitialEntryInfo = EntryInfo(entryInfo)
                mEntryToEdit = entryInfo
                _loaded.value = true
                if (overwritten)
                    _entryEditEvents.emit(EntryEditEvent.ShowOverwriteMessage)
            }
        }
    }

    /**
     * The loaded entry, once: afterwards the form has it, with the changes
     */
    fun takeEntryToEdit(): EntryInfo? = mEntryToEdit.also { mEntryToEdit = null }

    fun requestEntryValidation() {
        viewModelScope.launch {
            _onEntryValidationRequested.emit(Unit)
        }
    }

    fun scrollTo(viewPosition: Float) {
        viewModelScope.launch {
            _entryEditEvents.emit(EntryEditEvent.ScrollTo(viewPosition.toInt()))
        }
    }

    fun unlockAction() {
        actionLocked = false
    }

    fun saveEntryInfo(entryInfo: EntryInfo) {
        if (actionLocked.not()) {
            actionLocked = true
            viewModelScope.launch {
                mEntryId?.let {
                    _entryEditEvents.emit(
                        EntryEditEvent.UpdateEntry(entryInfo)
                    )
                } ?: mParentId?.let { parentId ->
                    _entryEditEvents.emit(
                        EntryEditEvent.CreateEntry(
                            parentId = parentId,
                            newEntry = entryInfo
                        )
                    )
                } ?: run {
                    actionLocked = false
                }
            }
        }
    }

    fun requestPassword() {
        viewModelScope.launch {
            _entryEditEvents.emit(EntryEditEvent.RequestPassword)
        }
    }

    fun selectPassword(password: CharArray) {
        viewModelScope.launch {
            _entryEditEvents.emit(EntryEditEvent.OnPasswordSelected(password))
        }
    }

    fun askToClose(closeType: CloseType) {
        viewModelScope.launch {
            _entryEditEvents.emit(EntryEditEvent.RetrieveEntryInfoForClosing(closeType))
        }
    }

    /**
     * @param currentEntryInfo the entry with the changes, null if it can't be saved as it is
     */
    fun askToCloseEntry(currentEntryInfo: EntryInfo?, closeType: CloseType) {
        viewModelScope.launch {
            _entryEditEvents.emit(
                if (backPressedAlreadyApproved || mInitialEntryInfo == currentEntryInfo)
                    EntryEditEvent.CloseEntry(closeType)
                else
                    EntryEditEvent.AskToDiscardChanges(closeType)
            )
        }
    }

    fun approveDiscardChanges(closeType: CloseType) {
        backPressedAlreadyApproved = true
        viewModelScope.launch {
            _entryEditEvents.emit(EntryEditEvent.CloseEntry(closeType))
        }
    }

    enum class CloseType {
        DATABASE_BACK_PRESSED,
        CANCEL_SPECIAL_MODE
    }

    sealed class EntryEditEvent {
        object RequestPassword : EntryEditEvent()

        class OnPasswordSelected(
            val password: CharArray
        ) : EntryEditEvent()

        data class ScrollTo(
            val viewPosition: Int
        ) : EntryEditEvent()

        data class CreateEntry(
            val parentId: GroupId,
            val newEntry: EntryInfo
        ) : EntryEditEvent()

        data class UpdateEntry(
            val entry: EntryInfo
        ) : EntryEditEvent()

        data class CloseEntry(
            val closeType: CloseType
        ) : EntryEditEvent()

        data class AskToDiscardChanges(
            val closeType: CloseType
        ) : EntryEditEvent()

        object ShowOverwriteMessage : EntryEditEvent()

        data class RetrieveEntryInfoForClosing(
            val closeType: CloseType
        ) : EntryEditEvent()
    }
}

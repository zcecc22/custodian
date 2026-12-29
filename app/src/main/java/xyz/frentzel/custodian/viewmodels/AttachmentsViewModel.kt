/*
 * Copyright 2026 Jeremy Jamet / Kunzisoft.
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import xyz.frentzel.custodian.database.element.Attachment
import xyz.frentzel.custodian.model.EntryAttachmentState

/**
 * The attachments of an entry, with the progress of saving one as a file
 */
class AttachmentsViewModel : ViewModel() {

    private val _attachments = MutableStateFlow<List<EntryAttachmentState>>(emptyList())
    val attachments = _attachments.asStateFlow()

    fun setAttachments(attachments: List<Attachment>) {
        _attachments.value = attachments.map { EntryAttachmentState(it) }
    }

    fun deleteAttachment(attachment: EntryAttachmentState) {
        _attachments.update { list -> list - attachment }
    }

    fun onAttachmentAction(newState: EntryAttachmentState) {
        _attachments.update { list ->
            list.map { if (it.attachment.name == newState.attachment.name) newState.copy() else it }
        }
    }
}

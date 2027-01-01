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
package xyz.frentzel.custodian.activities.fragments

import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.adapters.EntryAttachmentsItemsAdapter
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.utils.CharArrayUtil.clear
import xyz.frentzel.custodian.view.EntryEditView
import xyz.frentzel.custodian.view.showByFading
import xyz.frentzel.custodian.viewmodels.AttachmentsViewModel
import xyz.frentzel.custodian.viewmodels.EntryEditViewModel


class EntryEditFragment: DatabaseFragment() {

    private val mEntryEditViewModel: EntryEditViewModel by activityViewModels()
    private val mAttachmentsViewModel: AttachmentsViewModel by activityViewModels()

    private lateinit var rootView: View
    private lateinit var entryView: EntryEditView
    private lateinit var attachmentsContainerView: ViewGroup
    private lateinit var attachmentsAdapter: EntryAttachmentsItemsAdapter

    override fun onCreateView(inflater: LayoutInflater,
                              container: ViewGroup?,
                              savedInstanceState: Bundle?): View? {
        super.onCreateView(inflater, container, savedInstanceState)
        return inflater.inflate(R.layout.fragment_entry_edit, container, false)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        rootView = view
        // Hide only the first time
        if (savedInstanceState == null) {
            view.isVisible = false
        }
        entryView = view.findViewById(R.id.entry_edit_view)
        attachmentsContainerView = view.findViewById(R.id.entry_attachments_container)

        attachmentsAdapter = EntryAttachmentsItemsAdapter(requireContext()).apply {
            onDeleteButtonClickListener = mAttachmentsViewModel::deleteAttachment
            onListSizeChangedListener = { _, newSize ->
                attachmentsContainerView.isVisible = newSize != 0
            }
        }
        view.findViewById<RecyclerView>(R.id.entry_attachments_list).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            adapter = attachmentsAdapter
            (itemAnimator as SimpleItemAnimator).supportsChangeAnimations = false
        }

        entryView.apply {
            onGeneratePasswordClickListener = mEntryEditViewModel::requestPassword
            onDeletePasskeyClickListener = {
                askToDelete(R.string.passkey_delete, R.string.passkey_delete_warning, ::deletePasskey)
            }
            onDeleteKeyPairClickListener = {
                askToDelete(R.string.key_pair_delete, R.string.key_pair_delete_warning, ::deleteKeyPair)
            }
        }

        // Listen to focus changes to scroll to the focused field
        view.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus != null && isChildOf(newFocus, entryView)) {
                getFieldViewPosition(newFocus) { position ->
                    mEntryEditViewModel.scrollTo(position)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mEntryEditViewModel.loaded.collect { loaded ->
                        if (loaded) {
                            // Only the first time, to keep the changes
                            mEntryEditViewModel.takeEntryToEdit()?.let { entryInfo ->
                                entryView.setEntryInfo(entryInfo)
                                mAttachmentsViewModel.setAttachments(entryInfo.attachments)
                            }
                            rootView.showByFading()
                        }
                        // Apply timeout reset
                        resetAppTimeoutWhenViewFocusedOrChanged(rootView)
                    }
                }
                launch {
                    mAttachmentsViewModel.attachments.collect { attachments ->
                        attachmentsAdapter.assignItems(attachments)
                    }
                }
                launch {
                    mEntryEditViewModel.entryEditEvents.collect { event ->
                        when (event) {
                            is EntryEditViewModel.EntryEditEvent.OnPasswordSelected -> {
                                entryView.setPassword(event.password)
                                event.password.clear()
                            }
                            is EntryEditViewModel.EntryEditEvent.RetrieveEntryInfoForClosing -> {
                                mEntryEditViewModel.askToCloseEntry(
                                    currentEntryInfo = retrieveEntryInfo(),
                                    closeType = event.closeType
                                )
                            }
                            else -> {}
                        }
                    }
                }
                launch {
                    mEntryEditViewModel.onEntryValidationRequested.collect {
                        retrieveEntryInfo()?.let { entryInfo ->
                            mEntryEditViewModel.saveEntryInfo(entryInfo)
                        }
                    }
                }
            }
        }
    }

    override fun onDatabaseRetrieved(database: ContextualDatabase) {
        attachmentsAdapter.binaryCache = database.binaryCache
    }

    private fun askToDelete(buttonId: Int, warningId: Int, delete: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(warningId)
            .setPositiveButton(buttonId) { _, _ -> delete() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun retrieveEntryInfo(): EntryInfo? {
        return entryView.getEntryInfo()?.apply {
            attachments = mAttachmentsViewModel.attachments.value
                .map { it.attachment }.toMutableList()
        }
    }

    private fun isChildOf(child: View, parent: View): Boolean {
        var current: View? = child
        while (current != null) {
            if (current == parent) return true
            current = current.parent as? View
        }
        return false
    }

    private fun getFieldViewPosition(
        view: View,
        position: (Float) -> Unit
    ) {
        view.post {
            if (isChildOf(view, rootView)) {
                val rect = Rect()
                view.getDrawingRect(rect)
                (rootView as ViewGroup).offsetDescendantRectToMyCoords(view, rect)
                position.invoke(rect.top.toFloat())
            }
        }
    }
}

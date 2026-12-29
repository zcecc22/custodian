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

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.adapters.EntryAttachmentsItemsAdapter
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.model.EntryInfo
import xyz.frentzel.custodian.model.FieldProtection
import xyz.frentzel.custodian.utils.TimeUtil.getDateTimeString
import xyz.frentzel.custodian.view.EntryFieldsView
import xyz.frentzel.custodian.view.collapse
import xyz.frentzel.custodian.view.expand
import xyz.frentzel.custodian.view.showByFading
import xyz.frentzel.custodian.viewmodels.AttachmentsViewModel
import xyz.frentzel.custodian.viewmodels.EntryViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class EntryFragment: DatabaseFragment() {

    private lateinit var rootView: View
    private lateinit var fieldsView: EntryFieldsView

    private lateinit var creationDateView: TextView
    private lateinit var modificationDateView: TextView

    private lateinit var attachmentsContainerView: View
    private lateinit var attachmentsListView: RecyclerView
    private var attachmentsAdapter: EntryAttachmentsItemsAdapter? = null


    private val mEntryViewModel: EntryViewModel by activityViewModels()
    private val mAttachmentsViewModel: AttachmentsViewModel by activityViewModels()

    override fun onCreateView(inflater: LayoutInflater,
                              container: ViewGroup?,
                              savedInstanceState: Bundle?): View? {
        super.onCreateView(inflater, container, savedInstanceState)

        return inflater.inflate(R.layout.fragment_entry, container, false)
    }
    
    override fun onViewCreated(view: View,
                               savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rootView = view
        // Hide only the first time
        if (savedInstanceState == null) {
            view.isVisible = false
        }

        fieldsView = view.findViewById(R.id.entry_fields)

        fieldsView.apply {
            // Set copy buttons
            onChangeFieldProtectionClickListener = mEntryViewModel::requestChangeFieldProtection
            onCopyActionClickListener = mEntryViewModel::requestCopyField
            // OTP timer updated
            onOtpUpdatedListener = mEntryViewModel::onOtpElementUpdated
        }

        attachmentsContainerView = view.findViewById(R.id.entry_attachments_container)
        attachmentsListView = view.findViewById(R.id.entry_attachments_list)
        attachmentsListView.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
            (itemAnimator as SimpleItemAnimator).supportsChangeAnimations = false
        }

        creationDateView = view.findViewById(R.id.entry_created)
        modificationDateView = view.findViewById(R.id.entry_modified)

        context?.let { context ->
            attachmentsAdapter = EntryAttachmentsItemsAdapter(context)
            attachmentsAdapter?.onItemClickListener = { item ->
                mEntryViewModel.onAttachmentSelected(item.attachment)
            }
            attachmentsAdapter?.onListSizeChangedListener = { previousSize, newSize ->
                if (previousSize > 0 && newSize == 0) {
                    attachmentsContainerView.collapse(true)
                } else if (previousSize == 0 && newSize == 1) {
                    attachmentsContainerView.expand(true)
                } else {
                    attachmentsContainerView.isVisible = newSize != 0
                }
            }
            attachmentsListView.adapter = attachmentsAdapter
        }

        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    mEntryViewModel.entryUIState
                        .map { it.entryInfo }
                        .distinctUntilChanged()
                        .collect { entryInfo ->
                            entryInfo?.let {
                                assignEntryInfo(it)
                                // Smooth appearing
                                rootView.showByFading()
                            }
                        }
                }
                launch {
                    mAttachmentsViewModel.attachments.collect { attachments ->
                        attachmentsAdapter?.assignItems(attachments)
                    }
                }
                launch {
                    mEntryViewModel.entryEvents.collect { event ->
                        when (event) {
                            is EntryViewModel.EntryEvent.EntryLoaded -> {
                                resetAppTimeoutWhenViewFocusedOrChanged(rootView)
                            }
                            else -> {}
                        }
                    }
                }
                launch {
                    mEntryViewModel.onFieldProtectionUpdated.collect { fieldProtection ->
                        updateField(fieldProtection)
                    }
                }
            }
        }
    }

    override fun onDatabaseRetrieved(database: ContextualDatabase) {
        attachmentsAdapter?.binaryCache = database.binaryCache
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fieldsView.apply {
            onChangeFieldProtectionClickListener = null
            onCopyActionClickListener = null
            onOtpUpdatedListener = null
        }
        attachmentsAdapter?.apply {
            onItemClickListener = null
            onListSizeChangedListener = null
        }
        attachmentsListView.adapter = null
    }

    private fun assignEntryInfo(entryInfo: EntryInfo) {
        // Populate entry views
        fieldsView.setEntryInfo(entryInfo)

        // Assign attachments
        val attachments = entryInfo.attachments
        attachmentsContainerView.isVisible = attachments.isNotEmpty()
        mAttachmentsViewModel.setAttachments(attachments)

        // Assign dates
        creationDateView.text = entryInfo.creationTime.getDateTimeString(resources)
        modificationDateView.text = entryInfo.lastModificationTime.getDateTimeString(resources)
    }

    fun updateField(field: FieldProtection) {
        fieldsView.setFieldProtection(field)
    }

    companion object {

        fun getInstance(): EntryFragment {
            return EntryFragment().apply {
                arguments = Bundle()
            }
        }
    }
}

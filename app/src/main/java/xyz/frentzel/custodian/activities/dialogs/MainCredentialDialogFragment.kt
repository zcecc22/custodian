/*
 * Copyright 2022 Jeremy Jamet / Kunzisoft.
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
package xyz.frentzel.custodian.activities.dialogs

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.activityViewModels
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.registerOpenFile
import xyz.frentzel.custodian.activities.helpers.ExternalFileHelper.setOpenFileClickListener
import xyz.frentzel.custodian.database.MainCredential
import xyz.frentzel.custodian.database.exception.FileNotFoundDatabaseException
import xyz.frentzel.custodian.utils.DocumentInfo.Companion.getDocumentInfo
import xyz.frentzel.custodian.utils.getParcelableCompat
import xyz.frentzel.custodian.view.MainCredentialView
import xyz.frentzel.custodian.viewmodels.MainCredentialDialogViewModel

class MainCredentialDialogFragment : DatabaseDialogFragment() {

    private var mainCredentialView: MainCredentialView? = null

    private var openKeyFileResultLauncher: ExternalFileHelper.OpenFileResultLauncher = registerOpenFile { uri ->
        uri?.let {
            mainCredentialView?.populateKeyFileView(uri)
        }
    }

    private val mMainCredentialDialogViewModel: MainCredentialDialogViewModel by activityViewModels()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        activity?.let { activity ->

            var databaseUri: Uri? = null
            arguments?.apply {
                if (containsKey(KEY_ASK_CREDENTIAL_URI))
                    databaseUri = getParcelableCompat(KEY_ASK_CREDENTIAL_URI)
            }

            val builder = AlertDialog.Builder(activity)

            val root = activity.layoutInflater.inflate(R.layout.fragment_main_credential, null)
            mainCredentialView = root.findViewById(R.id.main_credential_view)
            databaseUri?.let {
                it.getDocumentInfo(requireContext())?.name?.let { name ->
                    root.findViewById<TextView>(R.id.title_database)?.text = name
                }

                builder.setView(root)
                    // Add action buttons
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        mMainCredentialDialogViewModel.validateMainCredential(
                            databaseUri = databaseUri,
                            mainCredential = retrieveMainCredential()
                        )
                    }
                    .setNegativeButton(android.R.string.cancel) { _, _ ->
                        mMainCredentialDialogViewModel.cancelMainCredential(
                            databaseUri = databaseUri
                        )
                    }

                mainCredentialView?.keyFileSelectionView
                    ?.setOpenFileClickListener(this, openKeyFileResultLauncher)
            } ?: run {
                mMainCredentialDialogViewModel.cancelMainCredential(
                    databaseUri = null,
                    error = FileNotFoundDatabaseException()
                )
                dismissAllowingStateLoss()
            }

            return builder.create()
        }

        return super.onCreateDialog(savedInstanceState)
    }

    private fun retrieveMainCredential(): MainCredential {
        return mainCredentialView?.getMainCredential() ?: MainCredential()
    }

    companion object {

        private const val KEY_ASK_CREDENTIAL_URI = "KEY_ASK_CREDENTIAL_URI"
        const val TAG_ASK_MAIN_CREDENTIAL = "TAG_ASK_MAIN_CREDENTIAL"

        fun getInstance(uri: Uri?): MainCredentialDialogFragment {
            val fragment = MainCredentialDialogFragment()
            val args = Bundle()
            args.putParcelable(KEY_ASK_CREDENTIAL_URI, uri)
            fragment.arguments = args
            return fragment
        }
    }
}

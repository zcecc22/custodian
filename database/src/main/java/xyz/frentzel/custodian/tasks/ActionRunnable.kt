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
package xyz.frentzel.custodian.tasks

import android.os.Bundle
import android.util.Log
import xyz.frentzel.custodian.database.exception.DatabaseException
import xyz.frentzel.custodian.database.exception.DatabaseInputException
import xyz.frentzel.custodian.database.exception.FileNotFoundDatabaseException
import java.io.FileNotFoundException

/**
 * Callback after a task is completed.
 */
abstract class ActionRunnable: Runnable {

    var result: Result = Result()

    override fun run() {
        try {
            onStartRun()
            onActionRun()
        } catch (runException: Exception) {
            setError(runException)
        }
        // Also after an error: this undoes a failed action and wipes the credentials
        try {
            onFinishRun()
        } catch (finishException: Exception) {
            setError(finishException)
        }
    }

    /**
     * Method called before the action to init parameters
     */
    open fun onStartRun() {}

    abstract fun onActionRun()

    /**
     * Method called when the action is finished
     */
    open fun onFinishRun() {}

    protected fun setError(message: String) {
        result.isSuccess = false
        result.exception = null
        result.message = message
        showLog()
    }

    protected fun setError(exception: Exception) {
        if (exception is DatabaseException) {
            setError(exception)
        } else {
            val dbException = when (exception) {
                is FileNotFoundException -> FileNotFoundDatabaseException()
                else -> DatabaseInputException(exception)
            }
            setError(dbException)
        }
    }

    protected fun setError(exception: DatabaseException) {
        result.isSuccess = false
        result.exception = exception
        result.message = exception.message
        showLog()
    }

    private fun showLog() {
        val message = if (result.message != null) ", message=${result.message}" else ""
        Log.e(TAG, "success=${result.isSuccess}$message", result.exception)
    }

    /**
     * Class to manage result from ActionRunnable
     */
    data class Result(
        var isSuccess: Boolean = true,
        var message: String? = null,
        var exception: DatabaseException? = null,
        var data: Bundle? = null
    ) {
        fun clear() {
            message = null
            exception = null
            data?.clear()
            data = null
        }
    }

    companion object {
        private const val TAG = "ActionRunnable"
    }
}

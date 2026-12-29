package xyz.frentzel.custodian.activities.legacy

import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.tasks.ActionRunnable

interface DatabaseRetrieval {
    fun onDatabaseRetrieved(database: ContextualDatabase)

    fun onDatabaseActionFinished(
        database: ContextualDatabase,
        actionTask: String,
        result: ActionRunnable.Result
    )
}
package xyz.frentzel.custodian

import androidx.lifecycle.ViewModelProvider
import java.lang.reflect.Modifier
import org.junit.rules.ExternalResource
import xyz.frentzel.custodian.app.database.AppDatabase
import xyz.frentzel.custodian.app.database.CipherDatabaseAction
import xyz.frentzel.custodian.app.database.FileDatabaseHistoryAction
import xyz.frentzel.custodian.utils.SingletonHolderParameter

/**
 * Each test has its own application, but AndroidX and our singletons keep the first one that
 * they see. It must be forgotten, or a test works with the settings and files of another.
 */
class FreshApplication : ExternalResource() {
    override fun before() {
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        val kept = factory.declaredFields.filter { Modifier.isStatic(it.modifiers) && it.type == factory }
        check(kept.isNotEmpty()) { "AndroidX keeps it somewhere else now" }
        kept.forEach { it.isAccessible = true; it.set(null, null) }

        val instance = SingletonHolderParameter::class.java.getDeclaredField("instance")
        instance.isAccessible = true
        listOf(AppDatabase, CipherDatabaseAction, FileDatabaseHistoryAction).forEach { instance.set(it, null) }
    }
}

package xyz.frentzel.custodian.utils

import android.app.Activity
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat

object KeyboardUtil {

    fun Activity.hideKeyboard(): Boolean {
        ContextCompat.getSystemService(this, InputMethodManager::class.java)?.let { inputManager ->
            this.currentFocus?.let { focus ->
                focus.windowToken?.let {windowToken ->
                    return inputManager.hideSoftInputFromWindow(
                        windowToken, 0)
                }
            }
        }
        return false
    }

    fun View.hideKeyboard(): Boolean {
        return ContextCompat.getSystemService(context, InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(windowToken, 0) ?: false
    }

    fun View.showKeyboard() {
        ContextCompat.getSystemService(context, InputMethodManager::class.java)
            ?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }
}

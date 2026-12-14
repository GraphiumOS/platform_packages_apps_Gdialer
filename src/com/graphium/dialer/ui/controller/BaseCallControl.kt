package com.graphium.dialer.ui.controller

import android.view.View
import com.graphium.dialer.service.CallUiState
import com.graphium.dialer.ui.view.CallControlButton

abstract class BaseCallControl(protected val view: CallControlButton) {
    
    open fun update(state: CallUiState) {
        view.visibility = if (isAvailable(state)) View.VISIBLE else View.GONE
        view.setCheckedSilently(isActive(state))
        view.isEnabled = isEnabled(state)
    }

    protected abstract fun isAvailable(state: CallUiState): Boolean
    abstract fun isActive(state: CallUiState): Boolean
    
    protected open fun isEnabled(state: CallUiState): Boolean = true

    fun setOnClickListener(listener: () -> Unit) {
        view.setOnClickListener { listener() }
    }
}

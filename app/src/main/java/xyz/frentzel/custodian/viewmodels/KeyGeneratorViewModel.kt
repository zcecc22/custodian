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
package xyz.frentzel.custodian.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.frentzel.custodian.utils.clear
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for generating keys.
 */
class KeyGeneratorViewModel : ViewModel() {

    private val _keyGenerated = MutableStateFlow<CharArray?>(null)

    /**
     * StateFlow representing the generated key.
     */
    val keyGenerated: StateFlow<CharArray?> = _keyGenerated.asStateFlow()

    private val _keyGeneratedValidated = MutableSharedFlow<Unit>()

    /**
     * SharedFlow triggered when the generated key is validated.
     */
    val keyGeneratedValidated: SharedFlow<Unit> = _keyGeneratedValidated.asSharedFlow()

    private val _requireKeyGeneration = MutableSharedFlow<Unit>()

    /**
     * SharedFlow triggered when a key generation is required.
     */
    val requireKeyGeneration: SharedFlow<Unit> = _requireKeyGeneration.asSharedFlow()

    /**
     * Set the generated key.
     */
    fun setKeyGenerated(value: CharArray?) {
        _keyGenerated.value = value?.copyOf()
    }

    /**
     * Validate the generated key.
     */
    fun validateKeyGenerated() {
        viewModelScope.launch {
            _keyGeneratedValidated.emit(Unit)
        }
    }

    /**
     * Require a key generation.
     */
    fun requireKeyGeneration() {
        viewModelScope.launch {
            _requireKeyGeneration.emit(Unit)
        }
    }

    override fun onCleared() {
        super.onCleared()
        _keyGenerated.value?.clear()
    }
}

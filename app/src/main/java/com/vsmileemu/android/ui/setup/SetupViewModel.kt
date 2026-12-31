package com.vsmileemu.android.ui.setup

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vsmileemu.android.data.preferences.AppPreferences
import com.vsmileemu.android.util.StorageHelper
import kotlinx.coroutines.*

class SetupViewModel(app: Application) : AndroidViewModel(app) {
    private val storage = StorageHelper(app)
    private val prefs = AppPreferences(app)
    var scanning by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun select(uri: Uri) {
        if (scanning) return
        scanning = true
        message = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    storage.takePersistablePermissions(uri)
                    storage.createFolders(uri).getOrThrow()
                }
                prefs.setStorageUri(uri)
                prefs.setSetupCompleted(true)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                message = "Could not open this folder. Choose a writable folder and allow access."
            } finally {
                scanning = false
            }
        }
    }
}

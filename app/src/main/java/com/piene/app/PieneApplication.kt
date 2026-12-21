package com.piene.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import com.piene.app.data.PieneRepository
import com.piene.app.engine.AppAndShortcutRepository
import com.piene.app.engine.SheveryBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PieneApplication : Application() {
    lateinit var repository: PieneRepository
        private set

    private val _pendingPermissionPrompt = MutableStateFlow<String?>(null)
    val pendingPermissionPrompt: StateFlow<String?> = _pendingPermissionPrompt.asStateFlow()

    fun requestPermissionPrompt(key: String) {
        _pendingPermissionPrompt.value = key
    }

    fun consumePermissionPrompt() {
        _pendingPermissionPrompt.value = null
    }

    override fun onCreate() {
        super.onCreate()
        repository = PieneRepository(this)
        SheveryBridge.init(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            AppAndShortcutRepository.trimMemory()
        }
    }

    companion object {
        fun get(context: Context): PieneApplication =
            context.applicationContext as PieneApplication
    }
}

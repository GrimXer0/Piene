package com.piene.app

import android.app.Application
import android.content.Context
import com.piene.app.data.PieneRepository
import com.piene.app.engine.SheveryBridge

class PieneApplication : Application() {
    lateinit var repository: PieneRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = PieneRepository(this)
        SheveryBridge.init(this)
    }

    companion object {
        fun get(context: Context): PieneApplication =
            context.applicationContext as PieneApplication
    }
}

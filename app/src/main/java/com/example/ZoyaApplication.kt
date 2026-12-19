package com.example

import android.app.Application
import com.example.service.ZoyaCoordinator

class ZoyaApplication : Application() {
    lateinit var coordinator: ZoyaCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        coordinator = ZoyaCoordinator(this)
    }
}

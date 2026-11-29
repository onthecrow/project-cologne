package com.onthecrow.projectcologne

import android.app.Application
import com.onthecrow.projectcologne.di.applicationModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class CologneApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@CologneApplication)
            modules(applicationModule)
        }
    }
}

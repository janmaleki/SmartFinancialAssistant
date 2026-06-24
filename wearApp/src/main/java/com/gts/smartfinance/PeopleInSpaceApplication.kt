package com.gts.smartfinance

import android.app.Application
import co.touchlab.kermit.Logger
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.gts.smartfinance.di.wearAppModule
import com.gts.smartfinance.di.wearImageLoader
import com.gts.smartfinance.common.di.initKoin
import com.gts.smartfinance.BuildConfig
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.logger.Level

class PeopleInSpaceApplication : Application(), KoinComponent, SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()

        initKoin {
            // https://github.com/InsertKoinIO/koin/issues/1188
            androidLogger(if (BuildConfig.DEBUG) Level.ERROR else Level.NONE)
            androidContext(this@PeopleInSpaceApplication)

            modules(wearImageLoader)
            modules(wearAppModule)
        }

        Logger.d { "PeopleInSpaceApplication" }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = get()
}


package com.pheremsicario.apexrgs.app

import android.annotation.SuppressLint
import android.content.Context
import androidx.startup.AppInitializer
import androidx.work.ListenableWorker
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.pheremsicario.apexrgs.app.shared.covers.CoverUtils
import com.pheremsicario.apexrgs.app.shared.startup.GameProcessInitializer
import com.pheremsicario.apexrgs.app.shared.startup.MainProcessInitializer
import com.pheremsicario.apexrgs.app.utils.android.isMainProcess
import com.pheremsicario.apexrgs.ext.feature.context.ContextHandler
import com.pheremsicario.apexrgs.lib.injection.HasWorkerInjector
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import dagger.android.AndroidInjector
import dagger.android.DispatchingAndroidInjector
import dagger.android.support.DaggerApplication
import javax.inject.Inject

class ApexApplication : DaggerApplication(), HasWorkerInjector, ImageLoaderFactory {
    @Inject
    lateinit var workerInjector: DispatchingAndroidInjector<ListenableWorker>

    @SuppressLint("CheckResult")
    override fun onCreate() {
        super.onCreate()

        val initializeComponent =
            if (isMainProcess()) {
                MainProcessInitializer::class.java
            } else {
                GameProcessInitializer::class.java
            }

        AppInitializer.getInstance(this).initializeComponent(initializeComponent)

        // Sith overhaul first-open: stored accent/palette/OSD choices
        // from the old look must not hide black/crimson. One-time;
        // the player can re-pick afterwards.
        val prefs = SharedPreferencesHelper.getSharedPreferences(this)
        if (prefs.getInt("sith_overhaul_version", 0) < 1) {
            prefs
                .edit()
                .putString("interface_accent", "APEX")
                .putInt("apex_game_menu_colors", 0)
                .putInt("apex_osd_color", 0)
                .putInt("sith_overhaul_version", 1)
                .commit()
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        ContextHandler.attachBaseContext(base)
    }

    override fun applicationInjector(): AndroidInjector<out DaggerApplication> {
        return DaggerApexApplicationComponent.builder().create(this)
    }

    override fun workerInjector(): AndroidInjector<ListenableWorker> = workerInjector

    override fun newImageLoader(): ImageLoader {
        return CoverUtils.buildImageLoader(applicationContext)
    }
}

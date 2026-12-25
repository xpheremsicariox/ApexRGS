package com.pheremsicario.apexrgs.app.tv

import com.pheremsicario.apexrgs.app.tv.folderpicker.TVFolderPickerActivity
import com.pheremsicario.apexrgs.app.tv.folderpicker.TVFolderPickerLauncher
import com.pheremsicario.apexrgs.app.tv.game.TVGameActivity
import com.pheremsicario.apexrgs.app.tv.gamemenu.TVGameMenuActivity
import com.pheremsicario.apexrgs.app.tv.input.TVGamePadBindingActivity
import com.pheremsicario.apexrgs.app.tv.input.TVGamePadShortcutBindingActivity
import com.pheremsicario.apexrgs.app.tv.main.MainTVActivity
import com.pheremsicario.apexrgs.app.tv.settings.TVSettingsActivity
import com.pheremsicario.apexrgs.lib.injection.PerActivity
import dagger.Module
import dagger.android.ContributesAndroidInjector

@Module
abstract class ApexTVApplicationModule {
    @PerActivity
    @ContributesAndroidInjector(modules = [MainTVActivity.Module::class])
    abstract fun tvMainActivity(): MainTVActivity

    @PerActivity
    @ContributesAndroidInjector
    abstract fun tvGameActivity(): TVGameActivity

    @PerActivity
    @ContributesAndroidInjector
    abstract fun tvGameMenuActivity(): TVGameMenuActivity

    @PerActivity
    @ContributesAndroidInjector
    abstract fun tvFolderPickerLauncher(): TVFolderPickerLauncher

    @PerActivity
    @ContributesAndroidInjector
    abstract fun tvFolderPickerActivity(): TVFolderPickerActivity

    @PerActivity
    @ContributesAndroidInjector
    abstract fun tvGamePadBindingActivity(): TVGamePadBindingActivity

    @PerActivity
    @ContributesAndroidInjector
    abstract fun tvGamePadShortcutBindingActivity(): TVGamePadShortcutBindingActivity

    @PerActivity
    @ContributesAndroidInjector(modules = [TVSettingsActivity.Module::class])
    abstract fun tvSettingsActivity(): TVSettingsActivity
}

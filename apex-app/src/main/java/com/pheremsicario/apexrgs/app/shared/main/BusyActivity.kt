package com.pheremsicario.apexrgs.app.shared.main

import android.app.Activity
import androidx.lifecycle.LifecycleOwner

interface BusyActivity : LifecycleOwner {
    fun activity(): Activity

    fun isBusy(): Boolean
}

package com.firstlimo.finance

import android.app.Application
import com.firstlimo.finance.utils.AppPreferencesHelper

class FirstLimoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPreferencesHelper.init(this)
    }
}

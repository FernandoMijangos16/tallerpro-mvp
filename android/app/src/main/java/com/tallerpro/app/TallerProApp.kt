package com.tallerpro.app

import android.app.Application
import com.tallerpro.app.data.push.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class TallerProApp : Application() {
    @Inject lateinit var notifications: NotificationHelper

    override fun onCreate() {
        super.onCreate()
        notifications.createChannel() // canal propio "taller_avisos"
    }
}

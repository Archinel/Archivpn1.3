package com.archivpn.app

import android.app.Application
import com.archivpn.app.data.AppInstance
import com.archivpn.app.data.Stats

class ArchivpnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppInstance.init(this)
        Stats.init(this)
    }
}

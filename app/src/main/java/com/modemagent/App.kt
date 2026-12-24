package com.modemagent

import android.app.Application
import com.modemagent.core.AgentLog
import com.modemagent.core.ConfigStore
import com.modemagent.core.DataUsage
import com.modemagent.core.IpTracker
import com.modemagent.core.Stats
import com.modemagent.core.Watchdog

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        AgentLog.init(this)
        ConfigStore.init(this)
        Stats.init(this)
        DataUsage.init(this)
        IpTracker.init(this)
        AgentLog.setMaxBytes(ConfigStore.get().logMaxBytes)
        try {
            Watchdog.schedule(this)
        } catch (_: Throwable) {
        }
    }

    companion object {
        lateinit var instance: App
            private set
    }
}

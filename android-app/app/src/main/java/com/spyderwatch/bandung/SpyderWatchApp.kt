package com.spyderwatch.bandung

import android.app.Application
import com.spyderwatch.bandung.data.local.CctvRepository
import com.spyderwatch.bandung.data.local.SpyderWatchDatabase
import com.spyderwatch.bandung.security.SecurityGovernanceManager
import org.osmdroid.config.Configuration

class SpyderWatchApp : Application() {

    lateinit var database: SpyderWatchDatabase
        private set

    lateinit var cctvRepository: CctvRepository
        private set

    lateinit var securityManager: SecurityGovernanceManager
        private set

    override fun onCreate() {
        super.onCreate()

        // Configure OSMDroid User-Agent so OpenStreetMap tiles load reliably
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = filesDir
            osmdroidTileCache = cacheDir.resolve("osmdroid")
        }

        database = SpyderWatchDatabase.getInstance(this)
        cctvRepository = CctvRepository(this, database)
        securityManager = SecurityGovernanceManager(database)
    }
}

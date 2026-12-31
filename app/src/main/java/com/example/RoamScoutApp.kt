package com.example

import android.app.Application
import com.example.data.ScoutRepository
import com.example.data.llm.LocalLlmEngine
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.remote.GooglePlacesClient
import com.example.data.remote.LocationHelper
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.ObscuraRunner
import com.example.data.remote.OsmTileCacheHelper
import com.example.data.remote.OverpassNominatimClient

class RoamScoutApp : Application() {

    lateinit var repository: ScoutRepository
        private set

    override fun onCreate() {
        super.onCreate()
        OsmTileCacheHelper.initialize(this)
        val db = AppDatabase.getInstance(this)
        val prefsRepo = PreferencesRepository(this)
        val networkMonitor = NetworkMonitor(this)
        val geoClient = OverpassNominatimClient()
        val googlePlacesClient = GooglePlacesClient()
        val obscuraRunner = ObscuraRunner(this)
        val llmEngine = LocalLlmEngine(this)
        val locationHelper = LocationHelper(this)

        repository = ScoutRepository(
            context = this,
            db = db,
            prefsRepo = prefsRepo,
            networkMonitor = networkMonitor,
            geoClient = geoClient,
            obscuraRunner = obscuraRunner,
            llmEngine = llmEngine,
            locationHelper = locationHelper,
            googlePlacesClient = googlePlacesClient
        )
    }
}

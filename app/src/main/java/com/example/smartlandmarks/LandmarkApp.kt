package com.example.smartlandmarks

import android.app.Application
import com.example.smartlandmarks.data.*
import org.osmdroid.config.Configuration
import java.io.File

class LandmarkApp : Application() {

    val repository by lazy {
        LandmarkRepository(this, LocalDatabase.open(this))
    }

    override fun onCreate() {
        super.onCreate()

        val config = Configuration.getInstance()

        config.load(
            this,
            getSharedPreferences("osmdroid", MODE_PRIVATE)
        )

        config.userAgentValue =
            "SmartLandmarks-CSE489/1.0 (contact: YOUR_EMAIL)"

        config.osmdroidBasePath =
            File(cacheDir, "osmdroid")

        config.osmdroidTileCache =
            File(cacheDir, "osmdroid/tiles")
    }
}
package com.example.smartlandmarks.ui

import com.example.smartlandmarks.data.Landmark

object Presentation {
    fun filter(items: List<Landmark>, minScore: Double?, sortDescending: Boolean): List<Landmark> {
        val filtered = items.filter { minScore == null || it.score >= minScore }
        return if (sortDescending) filtered.sortedByDescending { it.score } else filtered.sortedBy { it.score }
    }
    // Relative thirds, since API scores have no documented upper limit.
    fun scoreBand(score: Double, min: Double, max: Double): Int {
        if (max <= min) return 1
        val position = (score - min) / (max - min)
        return when { position < 1.0/3 -> 0; position < 2.0/3 -> 1; else -> 2 }
    }
    fun validCoordinates(lat: Double?, lon: Double?) = lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0
    fun distance(meters: Double) = if (meters >= 1000) String.format(java.util.Locale.US, "%.2f km", meters/1000) else String.format(java.util.Locale.US, "%.2f m", meters)
}

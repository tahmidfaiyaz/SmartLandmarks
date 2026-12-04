package com.example.smartlandmarks

import com.example.smartlandmarks.data.Landmark
import com.example.smartlandmarks.ui.Presentation
import org.junit.Assert.*
import org.junit.Test

class PresentationTest {
    private fun landmark(id: Long, score: Double) = Landmark(id, "L$id", 23.7, 90.4, "", score, 0, null)
    @Test fun filterAndSort() {
        val items = listOf(landmark(1, 5.0), landmark(2, 30.0), landmark(3, 15.0))
        assertEquals(listOf(2L, 3L), Presentation.filter(items, 10.0, true).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), Presentation.filter(items, null, false).map { it.id })
        assertTrue(Presentation.filter(items, 100.0, true).isEmpty())
    }
    @Test fun relativeScoreBands() {
        assertEquals(0, Presentation.scoreBand(0.0, 0.0, 90.0))
        assertEquals(1, Presentation.scoreBand(45.0, 0.0, 90.0))
        assertEquals(2, Presentation.scoreBand(90.0, 0.0, 90.0))
        assertEquals(1, Presentation.scoreBand(10.0, 10.0, 10.0))
    }
    @Test fun coordinatesAndDistance() {
        assertTrue(Presentation.validCoordinates(23.7, 90.4))
        assertFalse(Presentation.validCoordinates(91.0, 0.0))
        assertFalse(Presentation.validCoordinates(0.0, -181.0))
        assertFalse(Presentation.validCoordinates(null, 90.0))
        assertFalse(Presentation.validCoordinates(Double.NaN, 90.0))
        assertEquals("123.45 m", Presentation.distance(123.45))
        assertEquals("1.25 km", Presentation.distance(1250.0))
    }
}

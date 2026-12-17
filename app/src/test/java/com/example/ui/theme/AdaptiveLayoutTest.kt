package com.example.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun `computeOniWindowInfo classifies compact, medium, and expanded screens`() {
        val phonePortrait = computeOniWindowInfo(360.dp, 780.dp)
        assertEquals(OniWidthClass.Compact, phonePortrait.widthClass)
        assertFalse(phonePortrait.isLandscape)
        assertFalse(phonePortrait.useNavigationRail)
        assertFalse(phonePortrait.useTwoPane)

        val phoneLandscape = computeOniWindowInfo(740.dp, 360.dp)
        assertEquals(OniWidthClass.Medium, phoneLandscape.widthClass)
        assertTrue(phoneLandscape.isLandscape)
        assertTrue(phoneLandscape.useNavigationRail)
        assertTrue(phoneLandscape.useTwoPane)

        val tablet = computeOniWindowInfo(1024.dp, 768.dp)
        assertEquals(OniWidthClass.Expanded, tablet.widthClass)
        assertTrue(tablet.useNavigationRail)
        assertTrue(tablet.useTwoPane)
    }

    @Test
    fun `adaptiveColumnsForWidth respects horizontalPadding and min and max bounds`() {
        assertEquals(2, adaptiveColumnsForWidth(availableWidth = 320.dp, minItemWidth = 156.dp, horizontalPadding = 32.dp))
        assertEquals(3, adaptiveColumnsForWidth(availableWidth = 540.dp, minItemWidth = 156.dp, horizontalPadding = 32.dp))
        assertEquals(6, adaptiveColumnsForWidth(availableWidth = 1280.dp, minItemWidth = 156.dp, horizontalPadding = 32.dp))
    }

    @Test
    fun `adaptiveBrowseColumns and adaptiveMixColumns adapt across device widths`() {
        assertEquals(2, adaptiveBrowseColumns(280.dp))
        assertEquals(3, adaptiveBrowseColumns(360.dp))
        assertEquals(6, adaptiveBrowseColumns(720.dp))

        assertEquals(1, adaptiveMixColumns(280.dp))
        assertEquals(2, adaptiveMixColumns(360.dp))
        assertEquals(4, adaptiveMixColumns(720.dp))
    }
}

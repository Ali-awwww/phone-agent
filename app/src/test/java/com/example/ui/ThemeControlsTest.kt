package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.graphics.StrokeCap
import com.ali.theme.AliIconStyle
import com.ali.theme.AliIdentities
import com.ali.theme.aliControlSpec
import com.example.ui.theme.aliRestyleIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** عمق الثيم 1.1.2: شخصية عناصر التحكم وأيقونات داخلية بأسلوب العائلة. */
class ThemeControlsTest {

    @Test
    fun `cyberpunk controls are sharp with square progress cap and fast motion`() {
        val spec = aliControlSpec(AliIdentities.cyberpunk)
        assertEquals(0, spec.cornerPercent)
        assertEquals(2f, spec.cornerDp.value)
        assertEquals(StrokeCap.Square, spec.strokeCap)
        assertEquals(AliIconStyle.SHARP, spec.thumbIconStyle)
        assertEquals(150, spec.motionMs)
    }

    @Test
    fun `pill families get capsule controls and round cap`() {
        val spec = aliControlSpec(AliIdentities.oneUi)
        assertEquals(50, spec.cornerPercent)
        assertEquals(StrokeCap.Round, spec.strokeCap)
        assertEquals(AliIconStyle.ROUNDED, spec.thumbIconStyle)
    }

    @Test
    fun `soft families differ from sharp and standard`() {
        val ios = aliControlSpec(AliIdentities.ios)
        val classic = aliControlSpec(AliIdentities.classic)
        assertEquals(12f, ios.cornerDp.value)
        assertEquals(8f, classic.cornerDp.value)
        assertNotEquals(ios.cornerDp, aliControlSpec(AliIdentities.cyberpunk).cornerDp)
    }

    @Test
    fun `internal icons restyle to family style`() {
        val sharp = aliRestyleIcon(Icons.Rounded.Search, AliIconStyle.SHARP)
        assertEquals("Sharp.Search", sharp.name)
        val outlined = aliRestyleIcon(Icons.Rounded.Shield, AliIconStyle.OUTLINED)
        assertEquals("Outlined.Shield", outlined.name)
        val filled = aliRestyleIcon(Icons.Rounded.AutoAwesome, AliIconStyle.FILLED)
        assertEquals("Filled.AutoAwesome", filled.name)
        // نفس الأسلوب يبقى كما هو
        assertSame(
            Icons.Rounded.Search,
            aliRestyleIcon(Icons.Rounded.Search, AliIconStyle.ROUNDED),
        )
    }
}

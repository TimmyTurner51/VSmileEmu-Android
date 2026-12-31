package com.vsmileemu.android.ui.emulation

import com.vsmileemu.android.controller.ColorButtonLayout
import com.vsmileemu.android.native_bridge.ControllerInput
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class PadTest {
    @Test fun allLayoutsFitAndButtonsAreIndependentlyReachable() {
        for (layout in ColorButtonLayout.entries) {
            val sides = listOf(caps(layout, true), caps(layout, false))
            assertEquals(Key.entries.toSet(), sides.flatten().map { it.key }.toSet())
            for (side in sides) for (cap in side) {
                assertTrue(cap.x in cap.radius..(176f - cap.radius))
                assertTrue(cap.y in cap.radius..(292f - cap.radius))
                assertEquals(cap, side.hit(Contact(cap.x, cap.y)))
                for (other in side - cap) {
                    assertTrue(hypot(cap.x - other.x, cap.y - other.y) >= cap.radius + other.radius)
                }
            }
        }
    }

    @Test fun simultaneousButtonsAndDiagonal() {
        val state = inputFor(setOf(Key.ENTER, Key.BLUE, Key.HELP), -78f, -44f)
        assertEquals(ControllerInput(enter = true, blue = true, help = true,
            joystickX = -5, joystickY = 5), state)
    }

    @Test fun releaseAndDeadZoneAreNeutral() {
        assertEquals(ControllerInput.EMPTY, inputFor(emptySet(), 7f, -8f))
        assertNull(caps(ColorButtonLayout.CLASSIC, false).hit(Contact(0f, 0f)))
        assertEquals(-5, inputFor(emptySet(), 0f, 100f).joystickY)
    }

    @Test fun controllerLightsFollowWireOrder() {
        val colors = caps(ColorButtonLayout.CLASSIC, false).dropLast(1)
        assertEquals(listOf(8, 4, 2, 1), colors.map { it.key.led })
        assertEquals(0, Key.ENTER.led)
    }
}

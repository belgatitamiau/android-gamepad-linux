package com.gamepadbridge

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wire format of the 20-byte report sent to the server. The Python side
 * (server/tests/test_protocol.py) asserts the same offsets; keep in sync.
 */
class GamepadStateTest {

    @Test
    fun `report is 20 bytes with the documented layout`() {
        val state = GamepadState(
            gamepadId = 2,
            buttons = 0x0001_0001,      // A + HOME
            leftStickX = -12000,
            leftStickY = 9000,
            rightStickX = 100,
            rightStickY = -100,
            leftTrigger = 90,
            rightTrigger = 200,
        )
        val bytes = state.toByteArray()

        assertEquals(20, bytes.size)
        assertEquals(0, bytes[0].toInt())          // message type
        assertEquals(2, bytes[1].toInt())          // gamepad id
        assertEquals(0x01, bytes[2].toInt())       // buttons, little endian
        assertEquals(0x00, bytes[3].toInt())
        assertEquals(0x01, bytes[4].toInt())
        assertEquals(0x00, bytes[5].toInt())

        fun le16(offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

        assertEquals(-12000, le16(6).toShort().toInt())
        assertEquals(9000, le16(8).toShort().toInt())
        assertEquals(100, le16(10).toShort().toInt())
        assertEquals(-100, le16(12).toShort().toInt())
        assertEquals(90, bytes[14].toInt() and 0xFF)
        assertEquals(200, bytes[15].toInt() and 0xFF)
        assertTrue(
            bytes[16].toInt() != 0 || bytes[17].toInt() != 0 ||
                bytes[18].toInt() != 0 || bytes[19].toInt() != 0
        )
    }

    @Test
    fun `negative sticks round-trip as two's complement`() {
        val state = GamepadState(leftStickX = Short.MIN_VALUE, leftStickY = Short.MAX_VALUE)
        val bytes = state.toByteArray()
        assertArrayEquals(
            byteArrayOf(0x00, 0x80.toByte()),
            bytes.copyOfRange(6, 8),
        )
        assertArrayEquals(
            byteArrayOf(0xFF.toByte(), 0x7F),
            bytes.copyOfRange(8, 10),
        )
    }
}

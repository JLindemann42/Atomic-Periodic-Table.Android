package com.jlindemann.science.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** When the streak reminder comes. The same cases are checked on Windows (`StreakMathTest`). */
class StreakReminderTest {

    private fun reminder(streak: Int, lastPlay: String?, hour: Int): String? {
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 28, hour, 0)
        }
        return StreakManager.reminderAt(streak, lastPlay, now)
            ?.let { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(it) }
    }

    @Test
    fun `it comes the evening after the last play`() {
        assertEquals("2026-12-28 20:00", reminder(3, "2026-12-27", 18))
        // Played today, here or on another platform: not until tomorrow.
        assertEquals("2026-12-29 20:00", reminder(3, "2026-12-28", 18))
    }

    @Test
    fun `there is none without a streak to keep`() {
        assertEquals(null, reminder(3, "2026-12-27", 21)) // the evening's has been
        assertEquals(null, reminder(3, "2026-12-26", 18)) // lapsed
        assertEquals(null, reminder(2, "2026-12-27", 18)) // too short
        assertEquals(null, reminder(3, "not-a-date", 18))
        assertEquals(null, reminder(3, null, 18))
    }
}

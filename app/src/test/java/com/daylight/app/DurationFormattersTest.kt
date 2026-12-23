package com.daylight.app

import com.daylight.app.core.utilities.DaylightFormatters
import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormattersTest {

    @Test
    fun greetingForHour_mapsPeriodsAccurately() {
        assertEquals("Good morning.", DaylightFormatters.greetingForHour(7))
        assertEquals("Good afternoon.", DaylightFormatters.greetingForHour(14))
        assertEquals("Good evening.", DaylightFormatters.greetingForHour(19))
        assertEquals("Good night.", DaylightFormatters.greetingForHour(23))
        assertEquals("Good night.", DaylightFormatters.greetingForHour(2))
    }

    @Test
    fun formatDuration_formatsHoursAndMinutesDeterministically() {
        assertEquals("0m", DaylightFormatters.formatDuration(-5))
        assertEquals("45m", DaylightFormatters.formatDuration(45))
        assertEquals("2h", DaylightFormatters.formatDuration(120))
        assertEquals("7h 25m", DaylightFormatters.formatDuration(445))
    }
}

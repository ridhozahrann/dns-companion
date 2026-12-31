// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class ParentalControlsTest {
    @Test
    fun acceptsValidHalfHourIntervalsMidnightEndAndEmptySchedule() {
        val valid =
            RecreationSchedule(
                timezone = " UTC ",
                times =
                    mapOf(
                        DayOfWeek.MONDAY to RecreationWindow("08:00:00", "17:30:00"),
                        DayOfWeek.FRIDAY to RecreationWindow("20:30:00", "24:00:00"),
                    ),
            )
        val normalized = RecreationScheduleValidator.validate(valid)
        assertEquals("UTC", normalized.timezone)
        assertEquals(RecreationWindow("20:30:00", "24:00:00"), normalized.times?.get(DayOfWeek.FRIDAY))

        val cleared = RecreationScheduleValidator.validate(RecreationSchedule("UTC", emptyMap()))
        assertEquals(emptyMap<DayOfWeek, RecreationWindow>(), cleared.times)
    }

    @Test
    fun rejectsInvalidTimezoneNonHalfHourAndReversedIntervals() {
        assertInvalid(RecreationSchedule("Invalid/Zone", emptyMap()))
        assertInvalid(RecreationSchedule("UTC", null))
        assertInvalid(
            RecreationSchedule("UTC", mapOf(DayOfWeek.MONDAY to RecreationWindow("08:15:00", "09:00:00"))),
        )
        assertInvalid(
            RecreationSchedule("UTC", mapOf(DayOfWeek.MONDAY to RecreationWindow("10:00:00", "10:00:00"))),
        )
        assertInvalid(
            RecreationSchedule("UTC", mapOf(DayOfWeek.MONDAY to RecreationWindow("18:00:00", "17:00:00"))),
        )
        assertInvalid(
            RecreationSchedule("UTC", mapOf(DayOfWeek.MONDAY to RecreationWindow("23:00:00", "24:30:00"))),
        )
    }

    private fun assertInvalid(schedule: RecreationSchedule) {
        val error =
            try {
                RecreationScheduleValidator.validate(schedule)
                throw AssertionError("Expected validation failure")
            } catch (failure: AccountFailure) {
                failure.error
            }
        assertEquals(AccountError.PROFILE_WRITE_REJECTED, error)
    }
}

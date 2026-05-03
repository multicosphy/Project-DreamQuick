package com.dreamquick.feature.home

import com.dreamquick.core.common.time.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormattersTest {
    @Test
    fun `formatDuration returns mm ss for short duration`() {
        assertEquals("01:05", formatDuration(65_000L))
    }

    @Test
    fun `formatDuration returns hh mm ss for long duration`() {
        assertEquals("1:02:03", formatDuration(3_723_000L))
    }
}

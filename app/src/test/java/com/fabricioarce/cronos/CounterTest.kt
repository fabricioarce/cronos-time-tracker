package com.fabricioarce.cronos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CounterTest {
    private val counter = Counter("c", "Problemas", 0, 0, 0, 0)

    @Test fun adjustsValueAndDoesNotGoBelowZero() {
        assertEquals(counter, counter.adjustedBy(-1))
        assertEquals(1, counter.adjustedBy(1).value)
        assertEquals(counter, counter.adjustedBy(1).adjustedBy(-1))
    }

    @Test fun doesNotOverflowMaximumValue() {
        val maximum = counter.copy(value = Int.MAX_VALUE)
        assertEquals(maximum, maximum.adjustedBy(1))
    }

    @Test fun doesNotOfferDemoDataWhenOnlyCountersExist() {
        assertTrue(Backup().canSeedDemo)
        assertFalse(Backup(counters = listOf(counter)).canSeedDemo)
    }
}

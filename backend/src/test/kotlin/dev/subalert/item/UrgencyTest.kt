package dev.subalert.item

import dev.subalert.user.AlertThresholds
import kotlin.test.Test
import kotlin.test.assertEquals

class UrgencyTest {

    private val thresholds = AlertThresholds(warningDays = 14, dangerDays = 7, criticalDays = 3)

    @Test
    fun `urgency escalates as the payment date approaches`() {
        assertEquals(Urgency.NONE, Urgency.of(15, thresholds))
        assertEquals(Urgency.WARNING, Urgency.of(14, thresholds))
        assertEquals(Urgency.WARNING, Urgency.of(8, thresholds))
        assertEquals(Urgency.HIGH, Urgency.of(7, thresholds))
        assertEquals(Urgency.HIGH, Urgency.of(4, thresholds))
        assertEquals(Urgency.CRITICAL, Urgency.of(3, thresholds))
        assertEquals(Urgency.CRITICAL, Urgency.of(0, thresholds))
    }

    @Test
    fun `past payments are not urgent`() {
        assertEquals(Urgency.NONE, Urgency.of(-1, thresholds))
    }
}

package dev.subalert.item

import dev.subalert.user.AlertThresholds

/** Visual urgency of an upcoming outgoing payment; drives the red/amber colour coding in the UI. */
enum class Urgency {
    NONE, WARNING, HIGH, CRITICAL;

    companion object {
        fun of(daysUntil: Long, thresholds: AlertThresholds): Urgency = when {
            daysUntil < 0 -> NONE
            daysUntil <= thresholds.criticalDays -> CRITICAL
            daysUntil <= thresholds.dangerDays -> HIGH
            daysUntil <= thresholds.warningDays -> WARNING
            else -> NONE
        }
    }
}

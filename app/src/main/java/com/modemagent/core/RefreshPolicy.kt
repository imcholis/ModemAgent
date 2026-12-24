package com.modemagent.core

/** Action the loop should take after a probe or a refresh attempt. */
enum class Action { NONE, REFRESH, REBOOT }

/**
 * Pure decision logic for the reconnect state machine. No Android dependencies so
 * it can be unit-tested directly.
 *
 * Flow:
 *  - every failed probe increments `consecutiveFailures`
 *  - crossing `failuresBeforeRefresh` starts an outage and returns REFRESH
 *  - after each refresh attempt [onRefreshResult] is called with the verification
 *    result: success ends the outage, failure returns REFRESH again until
 *    `refreshAttempts` is exhausted, then REBOOT if allowed and outside cooldown
 */
class RefreshPolicy(
    val failuresBeforeRefresh: Int = 2,
    val refreshAttempts: Int = 2,
    val escalateReboot: Boolean = true,
    val rebootCooldownMs: Long = 30 * 60_000L
) {
    var consecutiveFailures: Int = 0
        private set
    var refreshAttemptsInOutage: Int = 0
        private set
    var inOutage: Boolean = false
        private set
    var lastRebootAt: Long = 0L
        private set

    /** Feed one probe result. */
    fun onProbe(success: Boolean, now: Long): Action {
        if (success) {
            reset()
            return Action.NONE
        }
        consecutiveFailures++
        if (!inOutage && consecutiveFailures >= failuresBeforeRefresh.coerceAtLeast(1)) {
            inOutage = true
            refreshAttemptsInOutage = 1
            return Action.REFRESH
        }
        return Action.NONE
    }

    /** Feed the outcome of one refresh attempt (verified internet after refresh). */
    fun onRefreshResult(success: Boolean, now: Long): Action {
        if (success) {
            reset()
            return Action.NONE
        }
        if (refreshAttemptsInOutage < refreshAttempts.coerceAtLeast(1)) {
            refreshAttemptsInOutage++
            return Action.REFRESH
        }
        if (escalateReboot && (lastRebootAt == 0L || now - lastRebootAt >= rebootCooldownMs)) {
            lastRebootAt = now
            refreshAttemptsInOutage = 0
            inOutage = false
            consecutiveFailures = 0
            return Action.REBOOT
        }
        // Cannot escalate yet: leave the outage open and retry from scratch later.
        reset()
        return Action.NONE
    }

    /** A user/API triggered refresh counts as the first attempt of an outage. */
    fun onManualRefresh() {
        inOutage = true
        refreshAttemptsInOutage = 1
        consecutiveFailures = failuresBeforeRefresh
    }

    fun markReboot(now: Long) {
        lastRebootAt = now
    }

    fun reset() {
        consecutiveFailures = 0
        refreshAttemptsInOutage = 0
        inOutage = false
    }
}

package com.haoze.diting.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class TunnelSessionMonitorTest {
    @Test fun unexpectedSessionExitIsReportedAsFailure() {
        var running = true
        var polls = 0
        assertThrows(IllegalStateException::class.java) {
            TunnelSessionMonitor.awaitExit(
                isRunning = { running },
                isStopping = { false },
                waitForNextPoll = {
                    polls++
                    running = false
                },
            )
        }
        assertEquals(1, polls)
    }

    @Test fun sessionThatAlreadyExitedIsReportedAsFailure() {
        assertThrows(IllegalStateException::class.java) {
            TunnelSessionMonitor.awaitExit(
                isRunning = { false },
                isStopping = { false },
                waitForNextPoll = { error("An exited session must not be polled") },
            )
        }
    }

    @Test fun requestedStopDoesNotReportFailure() {
        var stopping = false
        TunnelSessionMonitor.awaitExit(
            isRunning = { true },
            isStopping = { stopping },
            waitForNextPoll = { stopping = true },
        )
    }

    @Test fun staleGenerationDoesNotQueryTheReleasedEngine() {
        var engineQueried = false
        TunnelSessionMonitor.awaitExit(
            isRunning = {
                engineQueried = true
                false
            },
            isStopping = { true },
        )
        assertFalse(engineQueried)
    }

    @Test fun stopThatCoincidesWithSessionExitDoesNotReportFailure() {
        var running = true
        var stopping = false
        TunnelSessionMonitor.awaitExit(
            isRunning = { running },
            isStopping = { stopping },
            waitForNextPoll = {
                running = false
                stopping = true
            },
        )
    }
}

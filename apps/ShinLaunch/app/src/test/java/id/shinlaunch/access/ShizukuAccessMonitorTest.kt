package id.shinlaunch.access

import org.junit.Assert.assertEquals
import org.junit.Test

class ShizukuAccessMonitorTest {
    @Test fun disconnectedAlwaysWinsOverOtherFlags() {
        assertEquals(
            ShizukuAccessMonitor.Status.DISCONNECTED,
            ShizukuAccessMonitor.statusFor(false, true, true)
        )
    }

    @Test fun outdatedServerCannotBeAuthorized() {
        assertEquals(
            ShizukuAccessMonitor.Status.SERVER_OUTDATED,
            ShizukuAccessMonitor.statusFor(true, false, true)
        )
    }

    @Test fun connectedWithoutPermissionRequiresConsent() {
        assertEquals(
            ShizukuAccessMonitor.Status.PERMISSION_REQUIRED,
            ShizukuAccessMonitor.statusFor(true, true, false)
        )
    }

    @Test fun onlyConnectedSupportedAndGrantedStateIsAuthorized() {
        assertEquals(
            ShizukuAccessMonitor.Status.AUTHORIZED,
            ShizukuAccessMonitor.statusFor(true, true, true)
        )
    }
}

package id.shinlaunch.access

import org.junit.Assert.assertEquals
import org.junit.Test

class ShinAccessPolicyTest {
    @Test fun disconnectedAlwaysWinsOverOtherFlags() {
        assertEquals(ShizukuStatus.DISCONNECTED, ShinAccessPolicy.statusFor(false, true, true))
    }

    @Test fun outdatedServerCannotBeAuthorized() {
        assertEquals(ShizukuStatus.SERVER_OUTDATED, ShinAccessPolicy.statusFor(true, false, true))
    }

    @Test fun connectedWithoutPermissionRequiresConsent() {
        assertEquals(ShizukuStatus.PERMISSION_REQUIRED, ShinAccessPolicy.statusFor(true, true, false))
    }

    @Test fun onlyConnectedSupportedAndGrantedStateIsAuthorized() {
        assertEquals(ShizukuStatus.AUTHORIZED, ShinAccessPolicy.statusFor(true, true, true))
    }
}

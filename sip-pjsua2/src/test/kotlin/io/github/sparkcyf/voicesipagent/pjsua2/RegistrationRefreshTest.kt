package io.github.sparkcyf.voicesipagent.pjsua2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationRefreshTest {
    private fun config(expires: Int) =
        PjsipConfig(server = "pbx", username = "gw", password = "x", registerExpiresSec = expires)

    @Test fun renewsTwentyPercentBeforeExpiry() {
        assertEquals(60, config(300).registerRefreshMarginSec)
        assertEquals(120, config(600).registerRefreshMarginSec)
        assertEquals(12, config(60).registerRefreshMarginSec)
    }

    @Test fun retriesFailuresPjsuaGivesUpOn() {
        listOf(401, 403, 404, 407, 420, 488, 302).forEach { assertTrue("$it", PjsipEndpoint.needsAppRetry(it)) }
    }

    @Test fun leavesPjsuaRetriesAndSuccessAlone() {
        listOf(200, 408, 480, 500, 502, 503, 504, 600, 603, 0, -1).forEach {
            assertFalse("$it", PjsipEndpoint.needsAppRetry(it))
        }
    }
}

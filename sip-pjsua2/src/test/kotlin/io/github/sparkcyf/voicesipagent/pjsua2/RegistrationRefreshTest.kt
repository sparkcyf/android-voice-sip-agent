package io.github.sparkcyf.voicesipagent.pjsua2

import org.junit.Assert.assertEquals
import org.junit.Test

class RegistrationRefreshTest {
    private fun config(expires: Int) =
        PjsipConfig(server = "pbx", username = "gw", password = "x", registerExpiresSec = expires)

    @Test fun renewsTwentyPercentBeforeExpiry() {
        assertEquals(60, config(300).registerRefreshMarginSec)
        assertEquals(120, config(600).registerRefreshMarginSec)
        assertEquals(12, config(60).registerRefreshMarginSec)
    }
}

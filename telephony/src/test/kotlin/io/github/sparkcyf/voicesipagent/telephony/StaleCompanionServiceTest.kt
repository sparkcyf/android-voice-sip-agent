package io.github.sparkcyf.voicesipagent.telephony

import android.telecom.Call
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.*

/**
 * Issue #10: after a gateway call ends, the previous companion InCallService can stay attached
 * although Telecom no longer reports any call through it. The next outbound placement makes
 * [CellularEndpoint.hasCalls] true, so the service Telecom binds for that call must still replace
 * the stale one; otherwise onCallAdded is dropped and the placement times out after 10 s.
 */
class StaleCompanionServiceTest {
    private val endpoint = mock(CellularEndpoint::class.java)
    private val stale = service()
    private val fresh = service()

    private fun service(): GatewayInCallService {
        val s = mock(GatewayInCallService::class.java)
        doReturn(emptyList<Call>()).`when`(s).calls
        return s
    }

    private fun attached(): GatewayInCallService? = CellularEndpoint::class.java
        .getDeclaredField("service").apply { isAccessible = true }.get(null) as GatewayInCallService?

    @Before fun attachStaleService() {
        doNothing().`when`(endpoint).clearCalls(anyString(), anyBoolean())
        CellularEndpoint.current = endpoint
        CellularEndpoint.attachManagedService(stale, false)
        assertSame(stale, attached())
    }

    @After fun cleanUp() {
        CellularEndpoint.current = null
        CellularEndpoint.detachManagedService(fresh)
        CellularEndpoint.detachManagedService(stale)
    }

    @Test fun serviceBoundForAPendingPlacementReplacesAStaleService() {
        doReturn(true).`when`(endpoint).hasCalls // only the outbound placement is pending
        CellularEndpoint.attachManagedService(fresh, false)
        assertSame(fresh, attached())
        // The placement itself must survive the replacement.
        verify(endpoint).clearCalls("InCallService replaced", keepPending = true)
    }

    @Test fun sameKindInstanceReplacesAServiceThatStillShowsLiveCalls() {
        // Only one instance of a component runs per process: the old one is gone, whatever it reported.
        doReturn(true).`when`(endpoint).hasCalls
        doReturn(true).`when`(endpoint).hasTelecomCalls
        CellularEndpoint.attachManagedService(fresh, false)
        assertSame(fresh, attached())
        verify(endpoint).clearCalls("InCallService replaced", keepPending = true)
    }
}

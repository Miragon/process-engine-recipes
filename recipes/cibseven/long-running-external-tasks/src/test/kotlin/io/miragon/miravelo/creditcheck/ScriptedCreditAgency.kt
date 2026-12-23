package io.miragon.miravelo.creditcheck

import io.miragon.miravelo.creditcheck.application.port.outbound.CreditAgencyPort
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.util.concurrent.CopyOnWriteArrayList

/** Replaces the adapter of the credit agency: records every request and does what the test scripts, by default nothing. */
@TestComponent
@Primary
class ScriptedCreditAgency : CreditAgencyPort {

    private val receivedRequests = CopyOnWriteArrayList<CreditCheckRequestId>()

    @Volatile
    private var onRequest: (CreditCheckRequestId) -> Unit = {}

    val requests: List<CreditCheckRequestId>
        get() = receivedRequests.toList()

    fun onRequest(reaction: (CreditCheckRequestId) -> Unit) {
        onRequest = reaction
    }

    fun reset() {
        receivedRequests.clear()
        onRequest = {}
    }

    override fun requestCreditCheck(requestId: CreditCheckRequestId, applicationId: ApplicationId) {
        receivedRequests += requestId
        onRequest(requestId)
    }
}

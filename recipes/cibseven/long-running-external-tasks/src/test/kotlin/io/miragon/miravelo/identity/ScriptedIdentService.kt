package io.miragon.miravelo.identity

import io.miragon.miravelo.identity.adapter.outbound.identservice.IdentServiceAdapter
import io.miragon.miravelo.identity.application.port.outbound.IdentServicePort
import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Sits in front of the adapter of the ident service: records every request and by default passes it on to the
 * simulated ident service, which verifies for three lock durations. A test may script another reaction.
 */
@TestComponent
@Primary
class ScriptedIdentService(private val identServiceAdapter: IdentServiceAdapter) : IdentServicePort {

    private val receivedRequests = CopyOnWriteArrayList<IdentityVerificationRequestId>()

    @Volatile
    private var onVerify: (ApplicationId, IdentityVerificationRequestId) -> IdentityVerificationResult =
        identServiceAdapter::verifyIdentity

    val requests: List<IdentityVerificationRequestId>
        get() = receivedRequests.toList()

    fun onVerify(reaction: (ApplicationId, IdentityVerificationRequestId) -> IdentityVerificationResult) {
        onVerify = reaction
    }

    fun reset() {
        receivedRequests.clear()
        onVerify = identServiceAdapter::verifyIdentity
    }

    override fun verifyIdentity(
        applicationId: ApplicationId,
        requestId: IdentityVerificationRequestId,
    ): IdentityVerificationResult {
        receivedRequests += requestId
        return onVerify(applicationId, requestId)
    }
}

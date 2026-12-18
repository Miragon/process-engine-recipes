package io.miragon.miravelo.identity.application.service

import io.miragon.miravelo.identity.application.port.inbound.VerifyIdentityUseCase
import io.miragon.miravelo.identity.application.port.outbound.IdentServicePort
import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult
import org.springframework.stereotype.Service

/** The worker calls it in a thread of its own, while it keeps the task's lock. */
@Service
class VerifyIdentityService(private val identService: IdentServicePort) : VerifyIdentityUseCase {

    override fun verifyIdentity(applicationId: ApplicationId, requestId: IdentityVerificationRequestId): IdentityVerificationResult =
        identService.verifyIdentity(applicationId, requestId)
}

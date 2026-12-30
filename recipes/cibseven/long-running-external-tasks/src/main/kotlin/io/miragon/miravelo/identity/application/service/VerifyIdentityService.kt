package io.miragon.miravelo.identity.application.service

import io.miragon.miravelo.identity.application.port.inbound.VerifyIdentityUseCase
import io.miragon.miravelo.identity.application.port.outbound.IdentServicePort
import io.miragon.miravelo.identity.application.port.outbound.IdentityVerificationRepository
import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerification
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * The worker calls it in a thread of its own, while it keeps the task's lock. A task delivered again, because its
 * completion got lost, finds the stored result and does not ask the ident service a second time.
 */
@Service
@Transactional
class VerifyIdentityService(
    private val identService: IdentServicePort,
    private val repository: IdentityVerificationRepository,
) : VerifyIdentityUseCase {

    override fun verifyIdentity(applicationId: ApplicationId, requestId: IdentityVerificationRequestId): IdentityVerificationResult {
        repository.findById(requestId)?.let { return it.result }
        val result = identService.verifyIdentity(applicationId, requestId)
        repository.save(IdentityVerification(requestId, applicationId, result))
        return result
    }
}

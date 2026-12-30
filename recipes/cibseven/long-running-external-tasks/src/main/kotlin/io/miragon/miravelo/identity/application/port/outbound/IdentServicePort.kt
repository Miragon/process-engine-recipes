package io.miragon.miravelo.identity.application.port.outbound

import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult

fun interface IdentServicePort {
    /**
     * Checks the applicant's ID document and selfie and returns only when it is done, which takes minutes. The same
     * [requestId] must yield the same result: a verification is repeated after a failure or a lost lock.
     */
    fun verifyIdentity(applicationId: ApplicationId, requestId: IdentityVerificationRequestId): IdentityVerificationResult
}

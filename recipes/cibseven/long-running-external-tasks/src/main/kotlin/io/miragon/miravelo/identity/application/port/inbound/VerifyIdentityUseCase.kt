package io.miragon.miravelo.identity.application.port.inbound

import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult

fun interface VerifyIdentityUseCase {
    /** Blocks for the whole verification, which takes minutes. Throws when the identity could not be verified. */
    fun verifyIdentity(applicationId: ApplicationId, requestId: IdentityVerificationRequestId): IdentityVerificationResult
}

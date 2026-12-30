package io.miragon.miravelo.identity.application.port.outbound

import io.miragon.miravelo.identity.domain.IdentityVerification
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId

interface IdentityVerificationRepository {
    fun findById(requestId: IdentityVerificationRequestId): IdentityVerification?

    fun save(verification: IdentityVerification)
}

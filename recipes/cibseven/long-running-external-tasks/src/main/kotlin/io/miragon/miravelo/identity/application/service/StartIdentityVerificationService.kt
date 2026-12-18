package io.miragon.miravelo.identity.application.service

import io.miragon.miravelo.identity.application.port.inbound.StartIdentityVerificationUseCase
import io.miragon.miravelo.identity.application.port.outbound.IdentityVerificationProcess
import io.miragon.miravelo.identity.domain.ApplicationId
import org.springframework.stereotype.Service

@Service
class StartIdentityVerificationService(
    private val identityVerificationProcess: IdentityVerificationProcess,
) : StartIdentityVerificationUseCase {

    override fun startVerification(applicationId: ApplicationId): String = identityVerificationProcess.start(applicationId)
}

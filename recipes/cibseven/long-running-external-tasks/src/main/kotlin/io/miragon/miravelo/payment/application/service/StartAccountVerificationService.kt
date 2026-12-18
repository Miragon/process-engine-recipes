package io.miragon.miravelo.payment.application.service

import io.miragon.miravelo.payment.application.port.inbound.StartAccountVerificationUseCase
import io.miragon.miravelo.payment.application.port.outbound.AccountVerificationProcess
import io.miragon.miravelo.payment.domain.Iban
import org.springframework.stereotype.Service

@Service
class StartAccountVerificationService(
    private val accountVerificationProcess: AccountVerificationProcess,
) : StartAccountVerificationUseCase {

    override fun startAccountVerification(iban: Iban): String = accountVerificationProcess.start(iban)
}

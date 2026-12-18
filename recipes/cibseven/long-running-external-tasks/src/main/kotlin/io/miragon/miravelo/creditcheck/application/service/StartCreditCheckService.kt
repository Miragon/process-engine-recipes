package io.miragon.miravelo.creditcheck.application.service

import io.miragon.miravelo.creditcheck.application.port.inbound.StartCreditCheckUseCase
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckProcess
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class StartCreditCheckService(private val creditCheckProcess: CreditCheckProcess) : StartCreditCheckUseCase {

    override fun startCreditCheck(applicationId: ApplicationId): String = creditCheckProcess.start(applicationId)
}

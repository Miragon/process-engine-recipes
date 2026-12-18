package io.miragon.miravelo.creditcheck.application.service

import io.miragon.miravelo.creditcheck.application.port.inbound.RequestCreditCheckUseCase
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditAgencyPort
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.springframework.stereotype.Service

/** Called by the worker of the external task, which completes the task right after this returns. */
@Service
class RequestCreditCheckService(private val creditAgency: CreditAgencyPort) : RequestCreditCheckUseCase {

    override fun requestCreditCheck(requestId: CreditCheckRequestId, applicationId: ApplicationId) =
        creditAgency.requestCreditCheck(requestId, applicationId)
}

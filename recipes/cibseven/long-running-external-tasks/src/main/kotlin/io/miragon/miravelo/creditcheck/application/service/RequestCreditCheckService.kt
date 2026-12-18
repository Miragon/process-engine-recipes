package io.miragon.miravelo.creditcheck.application.service

import io.miragon.miravelo.creditcheck.application.port.inbound.RequestCreditCheckUseCase
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditAgencyPort
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckRepository
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheck
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Called by the worker of the external task, which completes the task only after this transaction has committed: a
 * result can therefore reach the process only for a request that is stored.
 */
@Service
@Transactional
class RequestCreditCheckService(
    private val creditAgency: CreditAgencyPort,
    private val repository: CreditCheckRepository,
) : RequestCreditCheckUseCase {

    override fun requestCreditCheck(requestId: CreditCheckRequestId, applicationId: ApplicationId) {
        repository.save(CreditCheck(requestId, applicationId))
        creditAgency.requestCreditCheck(requestId, applicationId)
    }
}

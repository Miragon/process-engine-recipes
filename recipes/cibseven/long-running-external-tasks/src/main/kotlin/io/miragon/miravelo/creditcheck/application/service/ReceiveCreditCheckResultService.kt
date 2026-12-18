package io.miragon.miravelo.creditcheck.application.service

import io.miragon.miravelo.creditcheck.application.port.inbound.ReceiveCreditCheckResultUseCase
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckProcess
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckRepository
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import io.miragon.miravelo.creditcheck.domain.ResultHandling
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Called when the agency delivers a result, in a request of its own, maybe hours after the request was sent and on
 * another instance of this service. The request id the agency sends back is the link: the engine finds the waiting
 * process by it, and this service its stored request. Of two results for the same request at once the engine's
 * optimistic locking lets only one correlate.
 */
@Service
@Transactional
class ReceiveCreditCheckResultService(
    private val creditCheckProcess: CreditCheckProcess,
    private val repository: CreditCheckRepository,
) : ReceiveCreditCheckResultUseCase {

    override fun receiveResult(requestId: CreditCheckRequestId, outcome: CreditCheckOutcome): ResultHandling {
        if (!creditCheckProcess.correlateResult(requestId, outcome)) {
            return if (creditCheckProcess.isSendingRequest(requestId)) ResultHandling.TOO_EARLY else ResultHandling.IGNORED
        }
        val creditCheck = checkNotNull(repository.findById(requestId)) { "No credit check was requested as ${requestId.value}" }
        repository.save(creditCheck.receive(outcome))
        return ResultHandling.CORRELATED
    }
}

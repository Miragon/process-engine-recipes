package io.miragon.miravelo.creditcheck.application.service

import io.miragon.miravelo.creditcheck.application.port.inbound.ReceiveCreditCheckResultUseCase
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckProcess
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import io.miragon.miravelo.creditcheck.domain.ResultHandling
import org.springframework.stereotype.Service

/**
 * Called when the agency delivers a result, in a request of its own, maybe hours after the request was sent and on
 * another instance of this service. Nothing of the request is kept in this service: the request id the agency sends
 * back is the only link, and the engine stores it as the waiting process's variable `creditCheckRequestId`. A crash
 * of this service therefore loses no waiting request, and of two results for the same request at once the engine's
 * optimistic locking lets only one correlate.
 */
@Service
class ReceiveCreditCheckResultService(private val creditCheckProcess: CreditCheckProcess) : ReceiveCreditCheckResultUseCase {

    override fun receiveResult(requestId: CreditCheckRequestId, outcome: CreditCheckOutcome): ResultHandling = when {
        creditCheckProcess.correlateResult(requestId, outcome) -> ResultHandling.CORRELATED
        creditCheckProcess.isSendingRequest(requestId) -> ResultHandling.TOO_EARLY
        else -> ResultHandling.IGNORED
    }
}

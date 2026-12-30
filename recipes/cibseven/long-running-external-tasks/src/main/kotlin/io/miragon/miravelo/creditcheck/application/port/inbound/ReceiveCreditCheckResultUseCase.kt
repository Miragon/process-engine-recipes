package io.miragon.miravelo.creditcheck.application.port.inbound

import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import io.miragon.miravelo.creditcheck.domain.ResultHandling

fun interface ReceiveCreditCheckResultUseCase {
    /** The reply half of send-and-reply: hands a result the agency delivered to the process that waits for it. */
    fun receiveResult(requestId: CreditCheckRequestId, outcome: CreditCheckOutcome): ResultHandling
}

package io.miragon.miravelo.creditcheck.application.port.outbound

import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId

interface CreditCheckProcess {
    /** Starts a credit check for the application, with its reply deadline, and returns the process instance id. */
    fun start(applicationId: ApplicationId): String

    /** Hands the result to the process that waits for [requestId]; false when no process waits for it. */
    fun correlateResult(requestId: CreditCheckRequestId, outcome: CreditCheckOutcome): Boolean

    /** True while the worker still holds the request: it has not reported the request as sent yet. */
    fun isSendingRequest(requestId: CreditCheckRequestId): Boolean
}

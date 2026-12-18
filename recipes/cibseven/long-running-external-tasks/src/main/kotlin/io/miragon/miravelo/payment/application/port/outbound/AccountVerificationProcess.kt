package io.miragon.miravelo.payment.application.port.outbound

import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.AccountVerificationResult
import io.miragon.miravelo.payment.domain.Iban

interface AccountVerificationProcess {
    /** Starts an account verification for [iban], with its deadline, and returns the process instance id. */
    fun start(iban: Iban): String

    /** Hands the result to the process that waits for [requestId]; false when no process waits for it. */
    fun correlateResult(requestId: AccountVerificationRequestId, result: AccountVerificationResult): Boolean
}

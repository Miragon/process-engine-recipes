package io.miragon.miravelo.payment.application.port.inbound

import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.Iban

fun interface VerifyAccountUseCase {
    /**
     * Asks the bank and hands its result to the process that waits for [requestId] in the receive task. Blocks for
     * minutes. Throws when neither attempt at the bank nor the correlation succeeds; the deadline timer then takes over.
     */
    fun verifyAccount(requestId: AccountVerificationRequestId, iban: Iban): Response

    enum class Response {
        /** The waiting process continues with the result. */
        CORRELATED,

        /** No process waits for the result any more: its deadline has passed. */
        NOT_WAITING,
    }
}

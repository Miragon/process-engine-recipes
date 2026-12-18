package io.miragon.miravelo.payment.application.port.outbound

import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.AccountVerificationResult
import io.miragon.miravelo.payment.domain.Iban

fun interface BankPort {
    /** Verifies the account and returns only when the bank has answered, which takes minutes. */
    fun verifyAccount(iban: Iban, requestId: AccountVerificationRequestId): AccountVerificationResult
}

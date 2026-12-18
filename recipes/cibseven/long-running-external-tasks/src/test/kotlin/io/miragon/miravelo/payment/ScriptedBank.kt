package io.miragon.miravelo.payment

import io.miragon.miravelo.payment.adapter.outbound.bank.BankAdapter
import io.miragon.miravelo.payment.application.port.outbound.BankPort
import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.AccountVerificationResult
import io.miragon.miravelo.payment.domain.Iban
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Sits in front of the adapter of the bank: records every request and by default passes it on to the simulated
 * bank, which verifies for three lock durations. A test may script another reaction.
 */
@TestComponent
@Primary
class ScriptedBank(private val bankAdapter: BankAdapter) : BankPort {

    private val receivedRequests = CopyOnWriteArrayList<AccountVerificationRequestId>()

    @Volatile
    private var onVerify: (Iban, AccountVerificationRequestId) -> AccountVerificationResult = bankAdapter::verifyAccount

    val requests: List<AccountVerificationRequestId>
        get() = receivedRequests.toList()

    fun onVerify(reaction: (Iban, AccountVerificationRequestId) -> AccountVerificationResult) {
        onVerify = reaction
    }

    fun reset() {
        receivedRequests.clear()
        onVerify = bankAdapter::verifyAccount
    }

    override fun verifyAccount(iban: Iban, requestId: AccountVerificationRequestId): AccountVerificationResult {
        receivedRequests += requestId
        return onVerify(iban, requestId)
    }
}

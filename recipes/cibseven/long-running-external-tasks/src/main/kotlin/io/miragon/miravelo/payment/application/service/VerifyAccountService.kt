package io.miragon.miravelo.payment.application.service

import io.miragon.miravelo.payment.application.port.inbound.VerifyAccountUseCase
import io.miragon.miravelo.payment.application.port.inbound.VerifyAccountUseCase.Response
import io.miragon.miravelo.payment.application.port.outbound.AccountVerificationProcess
import io.miragon.miravelo.payment.application.port.outbound.BankPort
import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.AccountVerificationResult
import io.miragon.miravelo.payment.domain.Iban
import org.springframework.stereotype.Service
import java.time.Duration

/** Runs after the service task has ended, while the process waits in the receive task: asks the bank, then correlates. */
@Service
class VerifyAccountService(
    private val bank: BankPort,
    private val accountVerificationProcess: AccountVerificationProcess,
) : VerifyAccountUseCase {

    override fun verifyAccount(requestId: AccountVerificationRequestId, iban: Iban): Response {
        val result = askBank(requestId, iban)
        val correlated = accountVerificationProcess.correlateResult(requestId, result)
        return if (correlated) Response.CORRELATED else Response.NOT_WAITING
    }

    private fun askBank(requestId: AccountVerificationRequestId, iban: Iban): AccountVerificationResult {
        repeat(ATTEMPTS - 1) {
            try {
                return bank.verifyAccount(iban, requestId)
            } catch (_: RuntimeException) {
                Thread.sleep(RETRY_DELAY)
            }
        }
        return bank.verifyAccount(iban, requestId)
    }

    companion object {
        const val ATTEMPTS = 3
        val RETRY_DELAY: Duration = Duration.ofSeconds(2)
    }
}

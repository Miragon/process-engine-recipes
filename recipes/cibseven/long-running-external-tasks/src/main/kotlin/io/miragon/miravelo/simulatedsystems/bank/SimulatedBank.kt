package io.miragon.miravelo.simulatedsystems.bank

import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Stands in for a bank API that verifies an account synchronously and slowly, then always answers `VERIFIED`. */
@RestController
@RequestMapping("/simulated/bank")
class SimulatedBank(private val properties: SimulatedBankProperties) {

    private val log = LoggerFactory.getLogger(javaClass)

    @PostMapping("/account-verifications")
    fun verifyAccount(
        @RequestHeader("Idempotency-Key") idempotencyKey: String,
        @RequestBody request: AccountVerificationRequest,
    ): AccountVerification {
        log.info("Bank verifies the account {} ({})", request.iban, idempotencyKey)
        Thread.sleep(properties.verificationTime)
        return AccountVerification(result = "VERIFIED")
    }

    data class AccountVerificationRequest(val iban: String)

    data class AccountVerification(val result: String)
}

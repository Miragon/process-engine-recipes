package io.miragon.miravelo.payment.adapter.outbound.bank

import io.miragon.miravelo.payment.application.port.outbound.BankPort
import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.AccountVerificationResult
import io.miragon.miravelo.payment.domain.Iban
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/** Calls the bank API, which verifies synchronously. The read timeout is the upper bound of one attempt. */
@Component
class BankAdapter(properties: BankProperties) : BankPort {

    private val bank = RestClient.builder()
        .baseUrl(properties.url)
        .requestFactory(SimpleClientHttpRequestFactory().apply { setReadTimeout(properties.readTimeout) })
        .build()

    override fun verifyAccount(iban: Iban, requestId: AccountVerificationRequestId): AccountVerificationResult {
        val verification = bank.post().uri("/account-verifications")
            .header("Idempotency-Key", requestId.value)
            .body(mapOf("iban" to iban.value))
            .retrieve()
            .body<AccountVerification>()
        return AccountVerificationResult.valueOf(checkNotNull(verification).result)
    }

    private data class AccountVerification(val result: String)
}

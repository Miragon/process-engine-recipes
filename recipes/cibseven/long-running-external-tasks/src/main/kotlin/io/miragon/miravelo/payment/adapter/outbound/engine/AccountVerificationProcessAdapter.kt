package io.miragon.miravelo.payment.adapter.outbound.engine

import io.miragon.miravelo.payment.adapter.process.AccountVerificationProcessApi
import io.miragon.miravelo.payment.adapter.process.Messages
import io.miragon.miravelo.payment.adapter.process.PaymentVariables
import io.miragon.miravelo.payment.application.port.outbound.AccountVerificationProcess
import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.AccountVerificationResult
import io.miragon.miravelo.payment.domain.Iban
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Talks to the engine only over its REST API, as a worker does with a remote engine. */
@Component
class AccountVerificationProcessAdapter(
    @Value("\${engine-rest.base-url}") baseUrl: String,
    private val properties: AccountVerificationProcessProperties,
) : AccountVerificationProcess {

    private val engineRest = RestClient.create(baseUrl)

    override fun start(iban: Iban): String {
        val deadline = Instant.now() + properties.verificationTimeout
        val request = mapOf(
            "businessKey" to iban.value,
            "variables" to mapOf(PaymentVariables.DEADLINE to dateVariable(deadline)),
        )
        val started = engineRest.post()
            .uri("/process-definition/key/{key}/start", AccountVerificationProcessApi.PROCESS_ID.value)
            .body(request)
            .retrieve()
            .body<StartedProcessInstance>()
        return checkNotNull(started).id
    }

    override fun correlateResult(requestId: AccountVerificationRequestId, result: AccountVerificationResult): Boolean {
        val message = mapOf(
            "messageName" to Messages.PAYMENT_ACCOUNT_VERIFIED.value,
            "correlationKeys" to mapOf(PaymentVariables.REQUEST_ID to stringVariable(requestId.value)),
            "processVariables" to mapOf(PaymentVariables.RESULT to stringVariable(result.name)),
        )
        return engineRest.post().uri("/message").body(message).exchange { _, response ->
            when {
                response.statusCode.is2xxSuccessful -> true
                // The engine answers 400 when no execution waits for the message with this correlation key.
                response.statusCode == HttpStatus.BAD_REQUEST -> false
                else -> throw IllegalStateException("The engine did not correlate the result of $requestId: HTTP ${response.statusCode}")
            }
        }
    }

    private fun stringVariable(value: String) = mapOf("value" to value, "type" to "String")

    private fun dateVariable(value: Instant) = mapOf("value" to ENGINE_DATE_FORMAT.format(value), "type" to "Date")

    private data class StartedProcessInstance(val id: String)

    private companion object {
        /** The date format the engine REST API expects by default. */
        val ENGINE_DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ").withZone(ZoneOffset.UTC)
    }
}

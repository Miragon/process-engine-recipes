package io.miragon.miravelo.creditcheck.adapter.outbound.engine

import io.miragon.miravelo.creditcheck.adapter.process.CreditCheckProcessApi
import io.miragon.miravelo.creditcheck.adapter.process.CreditCheckVariables
import io.miragon.miravelo.creditcheck.adapter.process.Messages
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckProcess
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Talks to the engine only over its REST API, as a worker does with a remote engine. */
@Component
class CreditCheckProcessAdapter(
    @Value("\${engine-rest.base-url}") baseUrl: String,
    private val properties: CreditCheckProcessProperties,
) : CreditCheckProcess {

    private val engineRest = RestClient.create(baseUrl)

    override fun start(applicationId: ApplicationId): String {
        val replyDeadline = Instant.now() + properties.replyTimeout
        val request = mapOf(
            "businessKey" to applicationId.value,
            "variables" to mapOf(CreditCheckVariables.REPLY_DEADLINE to dateVariable(replyDeadline)),
        )
        val started = engineRest.post()
            .uri("/process-definition/key/{key}/start", CreditCheckProcessApi.PROCESS_ID.value)
            .body(request)
            .retrieve()
            .body<StartedProcessInstance>()
        return checkNotNull(started).id
    }

    override fun correlateResult(requestId: CreditCheckRequestId, outcome: CreditCheckOutcome): Boolean {
        val message = mapOf(
            "messageName" to Messages.CREDIT_CHECK_RESULT_RECEIVED.value,
            "correlationKeys" to mapOf(CreditCheckVariables.REQUEST_ID to stringVariable(requestId.value)),
            "processVariables" to mapOf(CreditCheckVariables.OUTCOME to stringVariable(outcome.name)),
        )
        return engineRest.post().uri("/message").body(message).exchange { _, response ->
            when {
                response.statusCode.is2xxSuccessful -> true
                // The engine answers 400 when no execution waits for the message with this correlation key.
                response.statusCode == HttpStatus.BAD_REQUEST -> false
                else -> throw engineFailure("correlate the result of $requestId", response.statusCode)
            }
        }
    }

    override fun isSendingRequest(requestId: CreditCheckRequestId): Boolean =
        engineRest.get().uri("/external-task/{id}", requestId.value).exchange { _, response ->
            when {
                response.statusCode.is2xxSuccessful -> true
                response.statusCode == HttpStatus.NOT_FOUND -> false
                else -> throw engineFailure("look up external task $requestId", response.statusCode)
            }
        }

    private fun engineFailure(action: String, status: HttpStatusCode) =
        IllegalStateException("The engine did not $action: HTTP $status")

    private fun stringVariable(value: String) = mapOf("value" to value, "type" to "String")

    private fun dateVariable(value: Instant) = mapOf("value" to ENGINE_DATE_FORMAT.format(value), "type" to "Date")

    private data class StartedProcessInstance(val id: String)

    private companion object {
        /** The date format the engine REST API expects by default. */
        val ENGINE_DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ").withZone(ZoneOffset.UTC)
    }
}

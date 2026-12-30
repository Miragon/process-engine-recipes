package io.miragon.miravelo.contract.adapter.outbound.engine

import io.miragon.miravelo.contract.adapter.process.ContractDocumentProcessApi
import io.miragon.miravelo.contract.adapter.process.ContractVariables
import io.miragon.miravelo.contract.adapter.process.Messages
import io.miragon.miravelo.contract.application.port.outbound.ContractDocumentProcess
import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId
import io.miragon.miravelo.contract.domain.DocumentId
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
class ContractDocumentProcessAdapter(
    @Value("\${engine-rest.base-url}") baseUrl: String,
    private val properties: ContractDocumentProcessProperties,
) : ContractDocumentProcess {

    private val engineRest = RestClient.create(baseUrl)

    override fun start(applicationId: ApplicationId): String {
        val deadline = Instant.now() + properties.documentTimeout
        val request = mapOf(
            "businessKey" to applicationId.value,
            "variables" to mapOf(ContractVariables.DEADLINE to dateVariable(deadline)),
        )
        val started = engineRest.post()
            .uri("/process-definition/key/{key}/start", ContractDocumentProcessApi.PROCESS_ID.value)
            .body(request)
            .retrieve()
            .body<StartedProcessInstance>()
        return checkNotNull(started).id
    }

    override fun correlateDocument(requestId: ContractDocumentRequestId, documentId: DocumentId): Boolean {
        val message = mapOf(
            "messageName" to Messages.CONTRACT_CONTRACT_DOCUMENT_CREATED.value,
            "correlationKeys" to mapOf(ContractVariables.REQUEST_ID to stringVariable(requestId.value)),
            "processVariables" to mapOf(ContractVariables.DOCUMENT_ID to stringVariable(documentId.value)),
        )
        return engineRest.post().uri("/message").body(message).exchange { _, response ->
            when {
                response.statusCode.is2xxSuccessful -> true
                // The engine answers 400 when no execution waits for the message with this correlation key.
                response.statusCode == HttpStatus.BAD_REQUEST -> false
                else -> throw IllegalStateException("The engine did not correlate the document of $requestId: HTTP ${response.statusCode}")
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

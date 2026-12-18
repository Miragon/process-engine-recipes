package io.miragon.miravelo.identity.adapter.outbound.engine

import io.miragon.miravelo.identity.adapter.process.IdentityVerificationProcessApi
import io.miragon.miravelo.identity.application.port.outbound.IdentityVerificationProcess
import io.miragon.miravelo.identity.domain.ApplicationId
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/** Talks to the engine only over its REST API, as a worker does with a remote engine. */
@Component
class IdentityVerificationProcessAdapter(@Value("\${engine-rest.base-url}") baseUrl: String) : IdentityVerificationProcess {

    private val engineRest = RestClient.create(baseUrl)

    override fun start(applicationId: ApplicationId): String {
        val started = engineRest.post()
            .uri("/process-definition/key/{key}/start", IdentityVerificationProcessApi.PROCESS_ID.value)
            .body(mapOf("businessKey" to applicationId.value))
            .retrieve()
            .body<StartedProcessInstance>()
        return checkNotNull(started).id
    }

    private data class StartedProcessInstance(val id: String)
}

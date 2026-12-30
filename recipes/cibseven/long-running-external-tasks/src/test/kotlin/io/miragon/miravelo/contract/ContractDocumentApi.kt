package io.miragon.miravelo.contract

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.client.RestClient

/** Calls the service's REST API as a client would. */
@TestComponent
class ContractDocumentApi(@Value("\${server.port}") port: Int) {

    private val service = RestClient.create("http://localhost:$port/api")

    fun startContractDocument(applicationId: String): String {
        val started = service.post().uri("/contract-documents").body(mapOf("applicationId" to applicationId))
            .retrieve().body(Map::class.java)
        return checkNotNull(started)["processInstanceId"] as String
    }
}

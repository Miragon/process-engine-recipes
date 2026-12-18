package io.miragon.miravelo.creditcheck

import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.TestComponent
import org.springframework.http.HttpStatusCode
import org.springframework.web.client.RestClient

/** Calls the service's REST API as a client and the credit agency would. */
@TestComponent
class CreditCheckApi(@Value("\${server.port}") port: Int) {

    private val service = RestClient.create("http://localhost:$port/api")

    fun startCreditCheck(applicationId: String): String {
        val started = service.post().uri("/credit-checks").body(mapOf("applicationId" to applicationId))
            .retrieve().body(Map::class.java)
        return checkNotNull(started)["processInstanceId"] as String
    }

    fun deliverResult(requestId: CreditCheckRequestId, outcome: CreditCheckOutcome): Receipt =
        service.post().uri("/credit-check-results")
            .body(mapOf("requestId" to requestId.value, "outcome" to outcome))
            .exchange { _, response ->
                Receipt(response.statusCode, response.bodyTo(Map::class.java)?.get("handling") as String?)
            }

    data class Receipt(val status: HttpStatusCode, val handling: String?)
}

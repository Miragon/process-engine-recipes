package io.miragon.miravelo.payment

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.client.RestClient

/** Calls the service's REST API as a client would. */
@TestComponent
class AccountVerificationApi(@Value("\${server.port}") port: Int) {

    private val service = RestClient.create("http://localhost:$port/api")

    fun startAccountVerification(iban: String): String {
        val started = service.post().uri("/account-verifications").body(mapOf("iban" to iban))
            .retrieve().body(Map::class.java)
        return checkNotNull(started)["processInstanceId"] as String
    }
}

package io.miragon.miravelo.identity.adapter.outbound.identservice

import io.miragon.miravelo.identity.application.port.outbound.IdentServicePort
import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * Calls the ident service, which verifies synchronously. The read timeout is the upper bound of the work: the worker
 * keeps extending the lock for as long as this call runs, and no longer.
 */
@Component
class IdentServiceAdapter(properties: IdentServiceProperties) : IdentServicePort {

    private val identService = RestClient.builder()
        .baseUrl(properties.url)
        .requestFactory(SimpleClientHttpRequestFactory().apply { setReadTimeout(properties.readTimeout) })
        .build()

    override fun verifyIdentity(
        applicationId: ApplicationId,
        requestId: IdentityVerificationRequestId,
    ): IdentityVerificationResult {
        val verification = identService.post().uri("/identity-verifications")
            .header("Idempotency-Key", requestId.value)
            .body(mapOf("applicationId" to applicationId.value))
            .retrieve()
            .body<IdentityVerification>()
        return checkNotNull(verification).result
    }

    private data class IdentityVerification(val result: IdentityVerificationResult)
}

package io.miragon.miravelo.creditcheck.adapter.outbound.creditagency

import io.miragon.miravelo.creditcheck.application.port.outbound.CreditAgencyPort
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient

/**
 * Hands the request to the credit agency over HTTP. The agency answers 202 at once and later posts the result to
 * [CreditAgencyProperties.resultUrl]. Any other answer throws, and the worker reports a failure.
 */
@Component
class CreditAgencyAdapter(private val properties: CreditAgencyProperties) : CreditAgencyPort {

    private val creditAgency = RestClient.create(properties.url)

    override fun requestCreditCheck(requestId: CreditCheckRequestId, applicationId: ApplicationId) {
        val request = mapOf(
            "requestId" to requestId.value,
            "applicationId" to applicationId.value,
            "callbackUrl" to properties.resultUrl,
        )
        creditAgency.post().uri("/credit-checks").body(request).retrieve().toBodilessEntity()
    }
}

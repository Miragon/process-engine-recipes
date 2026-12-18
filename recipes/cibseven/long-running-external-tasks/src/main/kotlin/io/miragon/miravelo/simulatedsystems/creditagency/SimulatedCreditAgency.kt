package io.miragon.miravelo.simulatedsystems.creditagency

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Stands in for a credit agency that answers asynchronously: it accepts a request at once with 202, ignores a
 * request id it already works on, and after [replyDelay][SimulatedCreditAgencyProperties.replyDelay] delivers
 * `APPROVED` to the request's callback URL, like a webhook.
 */
@RestController
@RequestMapping("/simulated/credit-agency")
class SimulatedCreditAgency(private val properties: SimulatedCreditAgencyProperties) : DisposableBean {

    private val log = LoggerFactory.getLogger(javaClass)
    private val acceptedRequestIds = ConcurrentHashMap.newKeySet<String>()
    private val agencyWork = Executors.newSingleThreadScheduledExecutor()
    private val resultDelivery = RestClient.create()

    @PostMapping("/credit-checks")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun requestCreditCheck(@RequestBody request: CreditCheckRequest) {
        if (!acceptedRequestIds.add(request.requestId)) {
            log.info("Credit agency already works on request {}, ignores it", request.requestId)
            return
        }
        log.info("Credit agency accepted request {} for application {}", request.requestId, request.applicationId)
        agencyWork.schedule({ deliverResult(request) }, properties.replyDelay.toMillis(), TimeUnit.MILLISECONDS)
    }

    private fun deliverResult(request: CreditCheckRequest) {
        val result = mapOf("requestId" to request.requestId, "outcome" to "APPROVED")
        val status = resultDelivery.post().uri(request.callbackUrl).body(result).exchange { _, response ->
            "${response.statusCode} ${response.bodyTo(String::class.java)}"
        }
        log.info("Credit agency delivered the result of request {}: {}", request.requestId, status)
    }

    override fun destroy() {
        agencyWork.shutdownNow()
    }

    data class CreditCheckRequest(val requestId: String, val applicationId: String, val callbackUrl: String)
}

package io.miragon.miravelo.creditcheck.adapter.inbound.rest

import io.miragon.miravelo.creditcheck.application.port.inbound.ReceiveCreditCheckResultUseCase
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import io.miragon.miravelo.creditcheck.domain.ResultHandling
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Where the credit agency delivers a result. 409 asks the agency to deliver again later, because the request is still
 * being sent; 202 confirms the result, also when it is ignored, so the agency stops delivering it.
 */
@RestController
@RequestMapping("/api/credit-check-results")
class ReceiveCreditCheckResultController(private val useCase: ReceiveCreditCheckResultUseCase) {

    private val log = LoggerFactory.getLogger(javaClass)

    @PostMapping
    fun receiveResult(@RequestBody input: CreditCheckResultInput): ResponseEntity<ResultReceiptDto> {
        val handling = useCase.receiveResult(CreditCheckRequestId(input.requestId), input.outcome)
        log.info("Credit check result {} for request {}: {}", input.outcome, input.requestId, handling)
        val status = if (handling == ResultHandling.TOO_EARLY) HttpStatus.CONFLICT else HttpStatus.ACCEPTED
        return ResponseEntity.status(status).body(ResultReceiptDto(handling))
    }

    data class CreditCheckResultInput(val requestId: String, val outcome: CreditCheckOutcome)

    data class ResultReceiptDto(val handling: ResultHandling)
}

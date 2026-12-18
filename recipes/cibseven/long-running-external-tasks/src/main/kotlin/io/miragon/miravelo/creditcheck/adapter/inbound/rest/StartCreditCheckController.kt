package io.miragon.miravelo.creditcheck.adapter.inbound.rest

import io.miragon.miravelo.creditcheck.application.port.inbound.StartCreditCheckUseCase
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/credit-checks")
class StartCreditCheckController(private val useCase: StartCreditCheckUseCase) {

    @PostMapping
    fun startCreditCheck(@RequestBody input: StartCreditCheckInput): ResponseEntity<CreditCheckStartedDto> {
        val processInstanceId = useCase.startCreditCheck(ApplicationId(input.applicationId))
        return ResponseEntity.status(HttpStatus.CREATED).body(CreditCheckStartedDto(processInstanceId))
    }

    data class StartCreditCheckInput(val applicationId: String)

    data class CreditCheckStartedDto(val processInstanceId: String)
}

package io.miragon.miravelo.payment.adapter.inbound.rest

import io.miragon.miravelo.payment.application.port.inbound.StartAccountVerificationUseCase
import io.miragon.miravelo.payment.domain.Iban
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/account-verifications")
class StartAccountVerificationController(private val useCase: StartAccountVerificationUseCase) {

    @PostMapping
    fun startAccountVerification(@RequestBody input: StartAccountVerificationInput): ResponseEntity<AccountVerificationStartedDto> {
        val processInstanceId = useCase.startAccountVerification(Iban(input.iban))
        return ResponseEntity.status(HttpStatus.CREATED).body(AccountVerificationStartedDto(processInstanceId))
    }

    data class StartAccountVerificationInput(val iban: String)

    data class AccountVerificationStartedDto(val processInstanceId: String)
}

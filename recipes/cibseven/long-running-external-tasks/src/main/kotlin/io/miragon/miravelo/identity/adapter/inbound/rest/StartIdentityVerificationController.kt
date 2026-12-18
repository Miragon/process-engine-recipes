package io.miragon.miravelo.identity.adapter.inbound.rest

import io.miragon.miravelo.identity.application.port.inbound.StartIdentityVerificationUseCase
import io.miragon.miravelo.identity.domain.ApplicationId
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Called once the applicant has uploaded the photo of their ID document and a selfie. */
@RestController
@RequestMapping("/api/identity-verifications")
class StartIdentityVerificationController(private val useCase: StartIdentityVerificationUseCase) {

    @PostMapping
    fun startVerification(@RequestBody input: StartIdentityVerificationInput): ResponseEntity<IdentityVerificationStartedDto> {
        val processInstanceId = useCase.startVerification(ApplicationId(input.applicationId))
        return ResponseEntity.status(HttpStatus.CREATED).body(IdentityVerificationStartedDto(processInstanceId))
    }

    data class StartIdentityVerificationInput(val applicationId: String)

    data class IdentityVerificationStartedDto(val processInstanceId: String)
}

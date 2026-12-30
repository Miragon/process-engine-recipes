package io.miragon.miravelo.simulatedsystems.identservice

import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Stands in for an ident service that checks the photo of an ID document and a selfie synchronously: the call returns
 * only after [verificationTime][SimulatedIdentServiceProperties.verificationTime], and always with `VERIFIED`.
 */
@RestController
@RequestMapping("/simulated/ident-service")
class SimulatedIdentService(private val properties: SimulatedIdentServiceProperties) {

    private val log = LoggerFactory.getLogger(javaClass)

    @PostMapping("/identity-verifications")
    fun verifyIdentity(
        @RequestHeader("Idempotency-Key") idempotencyKey: String,
        @RequestBody request: IdentityVerificationRequest,
    ): IdentityVerification {
        log.info("Ident service verifies the applicant of application {} ({})", request.applicationId, idempotencyKey)
        Thread.sleep(properties.verificationTime)
        return IdentityVerification(result = "VERIFIED")
    }

    data class IdentityVerificationRequest(val applicationId: String)

    data class IdentityVerification(val result: String)
}

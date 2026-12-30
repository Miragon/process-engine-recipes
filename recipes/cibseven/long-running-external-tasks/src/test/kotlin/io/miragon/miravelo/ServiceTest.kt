package io.miragon.miravelo

import io.miragon.miravelo.contract.ContractDocumentApi
import io.miragon.miravelo.contract.ScriptedContractRenderer
import io.miragon.miravelo.creditcheck.CreditCheckApi
import io.miragon.miravelo.creditcheck.ScriptedCreditAgency
import io.miragon.miravelo.identity.IdentityVerificationApi
import io.miragon.miravelo.identity.ScriptedIdentService
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles

/**
 * The whole service on a real port, its workers polling the engine over REST, and scripted doubles in front of the
 * systems around it. Every test class uses this one annotation, so all of them share one application context.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@ActiveProfiles("test")
@Import(
    IdentityVerificationApi::class,
    ScriptedIdentService::class,
    CreditCheckApi::class,
    ScriptedCreditAgency::class,
    ContractDocumentApi::class,
    ScriptedContractRenderer::class,
)
annotation class ServiceTest

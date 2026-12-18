package io.miragon.miravelo.payment.adapter.inbound.cibseven

import io.miragon.miravelo.payment.adapter.process.PaymentVariables
import io.miragon.miravelo.payment.adapter.process.ServiceTasks
import io.miragon.miravelo.payment.application.port.inbound.VerifyAccountUseCase
import io.miragon.miravelo.payment.application.port.inbound.VerifyAccountUseCase.Response
import io.miragon.miravelo.payment.domain.AccountVerificationRequestId
import io.miragon.miravelo.payment.domain.Iban
import org.cibseven.bpm.client.spring.annotation.ExternalTaskSubscription
import org.cibseven.bpm.client.task.ExternalTask
import org.cibseven.bpm.client.task.ExternalTaskHandler
import org.cibseven.bpm.client.task.ExternalTaskService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.stereotype.Component
import java.util.concurrent.Executors

/**
 * Completes the task at once and only then starts the verification in a thread of its own. The service task ends with
 * `complete`, and the process waits in the receive task while the thread asks the bank, so the result can never arrive
 * too early. The running verification lives only in this instance's memory: a crash or a redeploy loses it, and the
 * deadline timer ends the process at `Manual verification needed`.
 */
@Component
@ExternalTaskSubscription(topicName = ServiceTasks.PAYMENT_REQUEST_ACCOUNT_VERIFICATION)
class RequestAccountVerificationWorker(
    private val useCase: VerifyAccountUseCase,
    properties: PaymentWorkerProperties,
) : ExternalTaskHandler, DisposableBean {

    private val log = LoggerFactory.getLogger(javaClass)
    private val verificationThreads = Executors.newFixedThreadPool(properties.workerThreads)

    override fun execute(externalTask: ExternalTask, externalTaskService: ExternalTaskService) {
        val requestId = AccountVerificationRequestId(externalTask.id)
        val iban = Iban(externalTask.businessKey)
        externalTaskService.complete(externalTask, mapOf(PaymentVariables.REQUEST_ID to requestId.value))
        verificationThreads.execute { verifyAccount(requestId, iban) }
    }

    private fun verifyAccount(requestId: AccountVerificationRequestId, iban: Iban) {
        try {
            when (useCase.verifyAccount(requestId, iban)) {
                Response.CORRELATED -> log.info("Account verification of request {} correlated", requestId.value)
                Response.NOT_WAITING -> log.warn("Account verification of request {} came after its deadline", requestId.value)
            }
        } catch (failure: RuntimeException) {
            log.warn("Account verification of request {} failed, the deadline takes over: {}", requestId.value, failure.message)
        }
    }

    override fun destroy() {
        verificationThreads.shutdownNow()
    }
}

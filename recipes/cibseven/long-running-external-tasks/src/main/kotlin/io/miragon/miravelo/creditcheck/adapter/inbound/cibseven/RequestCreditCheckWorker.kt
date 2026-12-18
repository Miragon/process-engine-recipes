package io.miragon.miravelo.creditcheck.adapter.inbound.cibseven

import io.miragon.miravelo.creditcheck.adapter.process.CreditCheckVariables
import io.miragon.miravelo.creditcheck.adapter.process.ServiceTasks
import io.miragon.miravelo.creditcheck.application.port.inbound.RequestCreditCheckUseCase
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.cibseven.bpm.client.spring.annotation.ExternalTaskSubscription
import org.cibseven.bpm.client.task.ExternalTask
import org.cibseven.bpm.client.task.ExternalTaskHandler
import org.cibseven.bpm.client.task.ExternalTaskService
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * The send half of send-and-reply: hands the request to the credit agency and completes the external task at once.
 * The task stays locked only for this call, not for the credit check itself, so its lock duration does not bound
 * how long the agency may take. The process then waits for the result in the receive task.
 */
@Component
@ExternalTaskSubscription(topicName = ServiceTasks.CREDIT_CHECK_REQUEST_CREDIT_CHECK)
class RequestCreditCheckWorker(private val useCase: RequestCreditCheckUseCase) : ExternalTaskHandler {

    override fun execute(externalTask: ExternalTask, externalTaskService: ExternalTaskService) {
        val requestId = CreditCheckRequestId(externalTask.id)
        try {
            useCase.requestCreditCheck(requestId, ApplicationId(externalTask.businessKey))
        } catch (agencyFailure: RuntimeException) {
            val retriesLeft = (externalTask.retries ?: ATTEMPTS) - 1
            externalTaskService.handleFailure(
                externalTask,
                "The credit agency did not accept the request",
                agencyFailure.stackTraceToString(),
                retriesLeft,
                RETRY_DELAY.toMillis(),
            )
            return
        }
        externalTaskService.complete(externalTask, mapOf(CreditCheckVariables.REQUEST_ID to requestId.value))
    }

    companion object {
        /** After the last failed attempt the engine raises an incident on the task. */
        const val ATTEMPTS = 3
        val RETRY_DELAY: Duration = Duration.ofSeconds(10)
    }
}

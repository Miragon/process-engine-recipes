package io.miragon.miravelo.contract.adapter.inbound.cibseven

import io.miragon.miravelo.contract.adapter.process.ContractVariables
import io.miragon.miravelo.contract.adapter.process.ServiceTasks
import io.miragon.miravelo.contract.application.port.inbound.CreateContractDocumentUseCase
import io.miragon.miravelo.contract.application.port.inbound.CreateContractDocumentUseCase.Response
import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId
import org.cibseven.bpm.client.spring.annotation.ExternalTaskSubscription
import org.cibseven.bpm.client.task.ExternalTask
import org.cibseven.bpm.client.task.ExternalTaskHandler
import org.cibseven.bpm.client.task.ExternalTaskService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.stereotype.Component
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors

/**
 * Ends the service task at once and creates the document afterwards, in a thread it starts itself:
 *
 * 1. [execute] completes the task with the external task id as request id. The service task has ended, and the
 *    process waits in the receive task, without an external task and without a lock.
 * 2. Only then it starts the thread, which runs [CreateContractDocumentUseCase]: the service renders the document
 *    and correlates it itself. The result can never arrive before the process waits for it.
 *
 * The thread lives only in this instance's memory: a crash or a redeploy loses it, and the deadline timer ends the
 * process at `Contract prepared manually`. A failure of the thread is only logged, for the same reason.
 */
@Component
@ExternalTaskSubscription(topicName = ServiceTasks.CONTRACT_REQUEST_CONTRACT_DOCUMENT)
class RequestContractDocumentWorker(
    private val useCase: CreateContractDocumentUseCase,
    properties: ContractWorkerProperties,
) : ExternalTaskHandler, DisposableBean {

    private val log = LoggerFactory.getLogger(javaClass)
    private val renderingThreads = Executors.newFixedThreadPool(properties.workerThreads)

    override fun execute(externalTask: ExternalTask, externalTaskService: ExternalTaskService) {
        val requestId = ContractDocumentRequestId(externalTask.id)
        val applicationId = ApplicationId(externalTask.businessKey)
        externalTaskService.complete(externalTask, mapOf(ContractVariables.REQUEST_ID to requestId.value))
        CompletableFuture
            .supplyAsync({ useCase.createContractDocument(requestId, applicationId) }, renderingThreads)
            .whenComplete { response, failure -> logOutcome(requestId, response, failure) }
    }

    private fun logOutcome(requestId: ContractDocumentRequestId, response: Response?, failure: Throwable?) {
        when (response) {
            Response.CORRELATED -> log.info("Contract document {} correlated", requestId.value)
            Response.NOT_WAITING -> log.warn("Contract document {} came after its deadline", requestId.value)
            null -> log.warn("Contract document {} failed, the deadline takes over: {}", requestId.value, failure?.message)
        }
    }

    override fun destroy() {
        renderingThreads.shutdownNow()
    }
}

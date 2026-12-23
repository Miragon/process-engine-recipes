package io.miragon.miravelo.contract.application.service

import io.miragon.miravelo.contract.application.port.inbound.CreateContractDocumentUseCase
import io.miragon.miravelo.contract.application.port.inbound.CreateContractDocumentUseCase.Response
import io.miragon.miravelo.contract.application.port.outbound.ContractDocumentProcess
import io.miragon.miravelo.contract.application.port.outbound.ContractDocumentRepository
import io.miragon.miravelo.contract.application.port.outbound.ContractRendererPort
import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.ContractDocument
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Runs after the service task has ended, while the process waits in the receive task: renders the document, stores
 * it and correlates it, in one transaction. The correlation comes last, so a document that cannot be stored is never
 * handed to the process.
 */
@Service
@Transactional
class CreateContractDocumentService(
    private val renderer: ContractRendererPort,
    private val repository: ContractDocumentRepository,
    private val contractDocumentProcess: ContractDocumentProcess,
) : CreateContractDocumentUseCase {

    override fun createContractDocument(requestId: ContractDocumentRequestId, applicationId: ApplicationId): Response {
        val document = ContractDocument(requestId, applicationId, renderer.render(applicationId))
        repository.save(document)
        val correlated = contractDocumentProcess.correlateDocument(requestId, document.documentId)
        return if (correlated) Response.CORRELATED else Response.NOT_WAITING
    }
}

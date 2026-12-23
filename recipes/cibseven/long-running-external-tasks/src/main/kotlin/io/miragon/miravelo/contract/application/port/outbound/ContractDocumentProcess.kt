package io.miragon.miravelo.contract.application.port.outbound

import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId
import io.miragon.miravelo.contract.domain.DocumentId

interface ContractDocumentProcess {
    /** Starts the contract document process for [applicationId], with its deadline, and returns the process instance id. */
    fun start(applicationId: ApplicationId): String

    /** Hands the document to the process that waits for [requestId]; false when no process waits for it. */
    fun correlateDocument(requestId: ContractDocumentRequestId, documentId: DocumentId): Boolean
}

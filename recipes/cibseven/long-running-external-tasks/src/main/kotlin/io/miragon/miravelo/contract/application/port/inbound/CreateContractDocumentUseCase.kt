package io.miragon.miravelo.contract.application.port.inbound

import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId

fun interface CreateContractDocumentUseCase {
    /**
     * Renders the contract document, which takes minutes, stores it and hands it to the process that waits for
     * [requestId]. Blocks for the whole rendering and throws when the document could not be created.
     */
    fun createContractDocument(requestId: ContractDocumentRequestId, applicationId: ApplicationId): Response

    enum class Response {
        /** The process waited for the document and continues with it. */
        CORRELATED,

        /** No process waits for the document any more: its deadline has passed. */
        NOT_WAITING,
    }
}

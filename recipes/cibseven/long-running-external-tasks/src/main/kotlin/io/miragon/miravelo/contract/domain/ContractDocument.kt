package io.miragon.miravelo.contract.domain

/** The rendered contract of one leasing application. */
data class ContractDocument(
    val requestId: ContractDocumentRequestId,
    val applicationId: ApplicationId,
    val documentId: DocumentId,
)

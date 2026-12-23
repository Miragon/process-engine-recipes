package io.miragon.miravelo.contract.application.port.outbound

import io.miragon.miravelo.contract.domain.ContractDocument
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId

interface ContractDocumentRepository {
    fun findById(requestId: ContractDocumentRequestId): ContractDocument?

    fun save(document: ContractDocument)
}

package io.miragon.miravelo.contract.adapter.outbound.db

import io.miragon.miravelo.contract.application.port.outbound.ContractDocumentRepository
import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.ContractDocument
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId
import io.miragon.miravelo.contract.domain.DocumentId
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component

/** Keeps the contract documents in `contract_documents`, in the transaction of the calling service. */
@Component
class ContractDocumentPersistenceAdapter(private val jdbc: JdbcClient) : ContractDocumentRepository {

    override fun findById(requestId: ContractDocumentRequestId): ContractDocument? =
        jdbc.sql("SELECT request_id, application_id, document_id FROM contract_documents WHERE request_id = ?")
            .param(requestId.value)
            .query { row, _ ->
                ContractDocument(
                    ContractDocumentRequestId(row.getString("request_id")),
                    ApplicationId(row.getString("application_id")),
                    DocumentId(row.getString("document_id")),
                )
            }
            .optional().orElse(null)

    override fun save(document: ContractDocument) {
        jdbc.sql("MERGE INTO contract_documents (request_id, application_id, document_id) KEY (request_id) VALUES (?, ?, ?)")
            .params(document.requestId.value, document.applicationId.value, document.documentId.value)
            .update()
    }
}

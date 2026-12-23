package io.miragon.miravelo.contract.domain

/** Names one contract document and links it back to the process that waits for it. The worker uses the id of the external task. */
@JvmInline
value class ContractDocumentRequestId(val value: String) {
    init {
        require(value.isNotBlank()) { "A contract document request id must not be blank" }
    }
}

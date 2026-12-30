package io.miragon.miravelo.contract.domain

/** Where the rendered contract document is stored. */
@JvmInline
value class DocumentId(val value: String) {
    init {
        require(value.isNotBlank()) { "A document id must not be blank" }
    }
}

package io.miragon.miravelo.payment.domain

/** The account to verify for the direct debit; the process instance carries it as business key. */
@JvmInline
value class Iban(val value: String) {
    init {
        require(value.isNotBlank()) { "An IBAN must not be blank" }
    }
}

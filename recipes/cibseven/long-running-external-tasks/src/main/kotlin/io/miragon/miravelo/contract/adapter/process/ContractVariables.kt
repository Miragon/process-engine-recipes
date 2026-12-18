package io.miragon.miravelo.contract.adapter.process

/** The process variables of contract-document.bpmn that the code reads or writes. */
object ContractVariables {
    /** Written by the worker when it completes the task; the document is correlated by it. */
    const val REQUEST_ID = "contractDocumentRequestId"

    /** Written at the start; the timer on the receive task fires at this point in time. */
    const val DEADLINE = "contractDocumentDeadline"

    /** Written when the document is correlated. */
    const val DOCUMENT_ID = "contractDocumentId"
}

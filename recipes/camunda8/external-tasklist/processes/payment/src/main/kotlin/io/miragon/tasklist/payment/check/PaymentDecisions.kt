package io.miragon.tasklist.payment.check

import io.miragon.tasklist.contract.DomainConflict
import io.miragon.tasklist.payment.Payment
import io.miragon.tasklist.payment.PaymentDecision
import io.miragon.tasklist.payment.PaymentRepository
import io.miragon.tasklist.payment.engine.EngineCommand
import io.miragon.tasklist.payment.engine.EngineOutbox
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class PaymentDecisions(
    private val payments: PaymentRepository,
    private val engine: EngineOutbox,
) {
    /**
     * Stores the decision together with the completion of its user task: both commit, or neither does. The task closes
     * once Camunda has got the completion from the outbox.
     */
    @Transactional
    fun record(userTaskKey: String, payment: Payment, decision: PaymentDecision) {
        if (!payments.decide(payment.id, decision)) throw DomainConflict("Payment ${payment.id} was decided already.")
        val variables = mapOf("paymentStatus" to decision.status.name, "rejectionReason" to decision.rejectionReason)
        engine.store(EngineCommand.CompleteUserTask(payment.id, userTaskKey, variables))
    }
}

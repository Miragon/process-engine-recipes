package io.miragon.tasklist.order.payment

import io.miragon.tasklist.contract.DomainConflict
import io.miragon.tasklist.order.engine.EngineCommand
import io.miragon.tasklist.order.engine.EngineOutbox
import io.miragon.tasklist.order.orders.Order
import io.miragon.tasklist.order.orders.OrderNotFound
import io.miragon.tasklist.order.orders.OrderRepository
import io.miragon.tasklist.order.orders.OrderStatus
import io.miragon.tasklist.order.orders.PaymentStatus
import io.miragon.tasklist.order.process.Messages
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** What the payment application reports to `POST /api/v1/orders/{orderId}/payment-result`. */
data class PaymentResult(
    val paymentId: String,
    val status: PaymentStatus,
    val reason: String? = null,
)

sealed interface PaymentResultDecision {
    data object Apply : PaymentResultDecision

    /** The same result arrived before; the payment application repeats it, for example after a timeout. */
    data object AlreadyApplied : PaymentResultDecision

    data class Contradiction(val reason: String) : PaymentResultDecision
}

/** Decides what a reported result means for the order, so the payment application may safely report it again. */
fun decide(order: Order, result: PaymentResult): PaymentResultDecision = when {
    order.paymentStatus == result.status && order.paymentId == result.paymentId -> PaymentResultDecision.AlreadyApplied
    order.paymentStatus != null ->
        PaymentResultDecision.Contradiction("Payment ${order.paymentId} of order ${order.id} was already reported as ${order.paymentStatus}.")
    order.paymentId != null && order.paymentId != result.paymentId ->
        PaymentResultDecision.Contradiction("Order ${order.id} waits for payment ${order.paymentId}, not ${result.paymentId}.")
    order.status != OrderStatus.AWAITING_PAYMENT ->
        PaymentResultDecision.Contradiction("Order ${order.id} does not wait for a payment, it is ${order.status}.")
    else -> PaymentResultDecision.Apply
}

@Service
class PaymentResults(
    private val orders: OrderRepository,
    private val engine: EngineOutbox,
) {

    /**
     * Stores the result together with the message for the order process. A quick payment can be ahead of the process;
     * Camunda keeps the message until the process waits for it.
     */
    @Transactional
    fun apply(orderId: String, result: PaymentResult) {
        val order = orders.lock(orderId) ?: throw OrderNotFound(orderId)
        when (val decision = decide(order, result)) {
            PaymentResultDecision.AlreadyApplied -> return
            is PaymentResultDecision.Contradiction -> throw DomainConflict(decision.reason)
            PaymentResultDecision.Apply -> {
                val (message, status) = when (result.status) {
                    PaymentStatus.PAID -> Messages.PAYMENT_RECEIVED to OrderStatus.PREPARING
                    PaymentStatus.REJECTED -> Messages.PAYMENT_REJECTED to OrderStatus.NOT_PAID
                }
                orders.recordPaymentResult(order.id, result.paymentId, result.status, result.reason, status)
                val variables = mapOf("paymentId" to result.paymentId, "paymentReason" to result.reason)
                engine.store(EngineCommand.SendMessage(order.id, message.value, variables))
            }
        }
    }
}

package io.miragon.tasklist.payment

import io.miragon.tasklist.payment.engine.EngineCommand
import io.miragon.tasklist.payment.engine.EngineOutbox
import io.miragon.tasklist.payment.process.PaymentProcessProcessApi
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * @property reminderAfter how long the payment may stay unchecked before the customer gets a reminder.
 * @property overdueAfter how long the payment may stay unchecked before it is rejected as overdue.
 */
@ConfigurationProperties("payment")
data class PaymentProcessProperties(
    val reminderAfter: Duration = Duration.ofDays(3),
    val overdueAfter: Duration = Duration.ofDays(14),
)

/** Starts `payment-process` (`bpmn/payment.bpmn`) for a payment. */
@Component
class PaymentProcess(
    private val engine: EngineOutbox,
    private val properties: PaymentProcessProperties,
) {
    /** The payment ID becomes the business ID of the process instance. Call it in the transaction that stores the payment. */
    fun start(payment: Payment) =
        engine.store(
            EngineCommand.StartProcess(
                payment.id,
                PaymentProcessProcessApi.PROCESS_ID.value,
                mapOf(
                    "paymentId" to payment.id,
                    "orderId" to payment.orderId,
                    "amount" to payment.amount,
                    "currency" to payment.currency,
                    "subject" to "Payment ${payment.id} · Order ${payment.orderId} · ${payment.invoiceAmount}",
                    "reminderAfter" to properties.reminderAfter.toString(),
                    "overdueAfter" to properties.overdueAfter.toString(),
                ),
            ),
        )
}

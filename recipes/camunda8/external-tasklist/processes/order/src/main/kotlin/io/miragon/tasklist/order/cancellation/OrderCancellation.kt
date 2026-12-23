package io.miragon.tasklist.order.cancellation

import io.miragon.tasklist.contract.DomainConflict
import io.miragon.tasklist.order.engine.EngineCommand
import io.miragon.tasklist.order.engine.EngineOutbox
import io.miragon.tasklist.order.orders.OrderNotFound
import io.miragon.tasklist.order.orders.OrderRepository
import io.miragon.tasklist.order.orders.OrderStatus
import io.miragon.tasklist.order.process.Messages
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * A customer cancels an order. That works only while sales checks it: the message interrupts the open task
 * "Check order", which the tasklist then shows as canceled.
 */
@Service
class OrderCancellation(
    private val orders: OrderRepository,
    private val engine: EngineOutbox,
) {

    /** Cancels the order, or does nothing if it is canceled already, so the customer may safely ask twice. */
    @Transactional
    fun cancel(orderId: String, reason: String?) {
        val order = orders.lock(orderId) ?: throw OrderNotFound(orderId)
        if (order.status == OrderStatus.CANCELED) return
        if (order.status != OrderStatus.CHECKING) throw DomainConflict("The order can no longer be canceled.")

        val cancelReason = reason?.trim()?.ifEmpty { null }
        orders.recordCancellation(order.id, cancelReason)
        engine.store(EngineCommand.SendMessage(order.id, Messages.ORDER_CANCELED.value, mapOf("cancelReason" to cancelReason)))
    }
}

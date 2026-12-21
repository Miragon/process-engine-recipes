package io.miragon.tasklist.order.orders

import io.miragon.tasklist.order.engine.ServiceTask
import io.miragon.tasklist.order.engine.ServiceTaskWorkers
import io.miragon.tasklist.order.process.ServiceTasks
import org.springframework.stereotype.Component

/**
 * The steps of the process that record its outcome on the order.
 *
 * A decline, a cancellation and a rejected payment are on the order already, because the application stores them before
 * it tells the process. Recording them again changes nothing.
 */
@Component
class OrderStatusWorkers(private val orders: OrderRepository, workers: ServiceTaskWorkers) {

    init {
        workers.register(ServiceTasks.ORDER_DECLINE, setOf("orderId")) { record(it, OrderStatus.DECLINED) }
        workers.register(ServiceTasks.ORDER_MARK_CANCELED, setOf("orderId")) { record(it, OrderStatus.CANCELED) }
        workers.register(ServiceTasks.ORDER_CANCEL_UNPAID, setOf("orderId")) { record(it, OrderStatus.NOT_PAID) }
        workers.register(ServiceTasks.ORDER_SHIP, setOf("orderId")) { record(it, OrderStatus.SHIPPED) }
    }

    private fun record(job: ServiceTask, status: OrderStatus): Map<String, Any?> {
        orders.updateStatus(job.string("orderId"), status)
        return emptyMap()
    }
}

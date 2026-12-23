package io.miragon.tasklist.order.placing

import io.miragon.tasklist.contract.ValidationFailed
import io.miragon.tasklist.order.catalog.Catalog
import io.miragon.tasklist.order.engine.EngineCommand
import io.miragon.tasklist.order.engine.EngineOutbox
import io.miragon.tasklist.order.orders.CURRENCY
import io.miragon.tasklist.order.orders.Customer
import io.miragon.tasklist.order.orders.NewLine
import io.miragon.tasklist.order.orders.OrderRepository
import io.miragon.tasklist.order.process.OrderProcessProcessApi
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class OrderPlacement(
    private val catalog: Catalog,
    private val orders: OrderRepository,
    private val engine: EngineOutbox,
) {

    /**
     * Stores the order together with the command that starts its process, and returns the order number. It becomes the
     * business ID of the process instance; the tasklist shows the `subject`.
     */
    @Transactional
    fun place(order: NewOrder): String {
        val items = catalog.items().associateBy { it.id }
        val errors = order.errors(items)
        if (errors.isNotEmpty()) throw ValidationFailed("The order is not complete. Check the marked fields.", errors)

        val customer = order.customer.let { Customer(it.name.trim(), it.email.trim(), it.address.trim()) }
        val lines = order.items.map { NewLine(it.itemId, it.quantity, items.getValue(it.itemId).price) }
        val total = lines.sumOf { it.price * it.quantity.toBigDecimal() }
        val orderId = orders.insert(customer, lines, total)

        val subject = "Order $orderId · ${customer.name} · ${total.toPlainString()} $CURRENCY"
        val variables = mapOf("orderId" to orderId, "subject" to subject)
        engine.store(EngineCommand.StartProcess(orderId, OrderProcessProcessApi.PROCESS_ID.value, variables))
        return orderId
    }
}

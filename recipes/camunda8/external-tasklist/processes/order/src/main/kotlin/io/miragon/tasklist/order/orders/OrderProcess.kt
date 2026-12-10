package io.miragon.tasklist.order.orders

import dev.bpmcrafters.processengineapi.correlation.CorrelateMessageCmd
import dev.bpmcrafters.processengineapi.correlation.Correlation
import dev.bpmcrafters.processengineapi.correlation.CorrelationApi
import io.miragon.bpmn.runtime.MessageName
import io.miragon.tasklist.order.engine.NoMessageSubscription
import io.miragon.tasklist.order.engine.await

/**
 * Correlates a message to the order process that waits for it with the order number as correlation key.
 *
 * Unlike publishing, correlating tells right away whether an instance was waiting; if none was, this returns false.
 * The application never sends messages to the processes of other applications.
 */
fun CorrelationApi.correlateToOrder(message: MessageName, orderId: String, variables: Map<String, Any?> = emptyMap()): Boolean =
    try {
        correlateMessage(CorrelateMessageCmd(message.value, variables, Correlation.withKey(orderId))).await()
        true
    } catch (e: NoMessageSubscription) {
        false
    }

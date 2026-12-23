package io.miragon.tasklist.order.engine.camunda

import dev.bpmcrafters.processengineapi.CommonRestrictions
import dev.bpmcrafters.processengineapi.Empty
import dev.bpmcrafters.processengineapi.MetaInfo
import dev.bpmcrafters.processengineapi.MetaInfoAware
import dev.bpmcrafters.processengineapi.correlation.CorrelateMessageCmd
import dev.bpmcrafters.processengineapi.correlation.CorrelationApi
import io.camunda.client.CamundaClient
import io.camunda.client.api.command.ProblemException
import java.time.Duration
import java.util.concurrent.CompletableFuture

/**
 * Publishes a message with an ID, by which Camunda recognizes one that is sent again. The C8 adapter 2026.11.1 publishes
 * without an ID. It runs in the caller's thread and throws Camunda's exception.
 */
class C8CorrelationApi(private val camunda: CamundaClient) : CorrelationApi {

    override fun correlateMessage(cmd: CorrelateMessageCmd): CompletableFuture<Empty> {
        ensureSupported(cmd.restrictions)
        try {
            camunda.newPublishMessageCommand()
                .messageName(cmd.messageName)
                .correlationKey(cmd.correlation.get().correlationKey)
                .messageId(cmd.restrictions.getValue(CommonRestrictions.MESSAGE_ID))
                .timeToLive(TIME_TO_LIVE)
                .variables(cmd.get())
                .send().join()
        } catch (e: ProblemException) {
            // Camunda has the message already, from an earlier attempt.
            if (e.details()?.title != "ALREADY_EXISTS") throw e
        }
        return CompletableFuture.completedFuture(Empty)
    }

    override fun getSupportedRestrictions(): Set<String> = setOf(CommonRestrictions.MESSAGE_ID)

    override fun meta(instance: MetaInfoAware): MetaInfo = throw UnsupportedOperationException("The recipe reads no meta information.")

    private companion object {
        /**
         * How long Camunda keeps a message for a process that does not wait for it yet, and remembers its ID. A process
         * can be behind for as long as an incident stays open.
         */
        val TIME_TO_LIVE: Duration = Duration.ofDays(7)
    }
}

package io.miragon.tasklist.order.engine

import dev.bpmcrafters.processengineapi.CommonRestrictions
import dev.bpmcrafters.processengineapi.correlation.CorrelateMessageCmd
import dev.bpmcrafters.processengineapi.correlation.Correlation
import dev.bpmcrafters.processengineapi.correlation.CorrelationApi
import dev.bpmcrafters.processengineapi.process.StartProcessApi
import dev.bpmcrafters.processengineapi.process.StartProcessByDefinitionCmd
import dev.bpmcrafters.processengineapi.task.UserTaskCompletionApi
import io.miragon.tasklist.contract.provider.completeUserTask
import io.namastack.outbox.Outbox
import io.namastack.outbox.annotation.OutboxFallbackHandler
import io.namastack.outbox.annotation.OutboxHandler
import io.namastack.outbox.handler.OutboxFailureContext
import io.namastack.outbox.handler.OutboxFallbackDisposition
import io.namastack.outbox.handler.OutboxRecordMetadata
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * A command for the process engine. The outbox stores it as JSON with the name of its class, so let it drain before you
 * rename, move or change one of these classes. A waiting command of an unknown class is never sent, and it pauses the
 * whole outbox for 30 s again and again.
 */
sealed interface EngineCommand {
    /** The business ID of the process instance. Its commands are sent one after the other, in the order they were stored. */
    val businessKey: String

    data class StartProcess(
        override val businessKey: String,
        val processId: String,
        val variables: Map<String, Any?>,
    ) : EngineCommand

    /** The [businessKey] is also the correlation key. */
    data class SendMessage(
        override val businessKey: String,
        val messageName: String,
        val variables: Map<String, Any?>,
    ) : EngineCommand

    data class CompleteUserTask(
        override val businessKey: String,
        val userTaskKey: String,
        val variables: Map<String, Any?> = emptyMap(),
    ) : EngineCommand
}

/**
 * Keeps the commands for the process engine in the application's own database. The engine takes no part in a
 * transaction there, so a command sent from inside one could reach the engine without the change it belongs to, or get
 * lost after it. Stored here, both commit or neither does, and [EngineCommandSender] sends the command after the commit.
 *
 * The caller therefore never learns what the engine answers: check first whatever has to be refused.
 */
@Component
class EngineOutbox(private val outbox: Outbox) {

    /** Call it in the transaction of the change; without a transaction it fails. */
    fun store(command: EngineCommand) = outbox.schedule(command, command.businessKey)
}

/**
 * Sends the stored commands and repeats each one until the engine has taken it (`namastack.outbox` in application.yaml).
 * If only the answer got lost, the engine gets the command twice, and the second one must change nothing: a start is
 * recognized by its business ID, a message by the ID of its outbox record, and a completed user task is gone.
 */
@Component
class EngineCommandSender(
    private val processes: StartProcessApi,
    private val messages: CorrelationApi,
    private val userTasks: UserTaskCompletionApi,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @OutboxHandler(id = "engine-command")
    fun send(command: EngineCommand, record: OutboxRecordMetadata) {
        try {
            when (command) {
                is EngineCommand.StartProcess -> start(command)
                is EngineCommand.SendMessage -> correlate(command, record)
                is EngineCommand.CompleteUserTask -> complete(command, record)
            }
        } catch (e: RuntimeException) {
            log.warn("Attempt {} to send {} of {} failed: {}", record.attempt, command.javaClass.simpleName, command.businessKey, e.toString())
            throw e
        }
    }

    private fun start(command: EngineCommand.StartProcess) {
        val variables = command.variables + (CommonRestrictions.BUSINESS_KEY to command.businessKey)
        try {
            processes.startProcess(StartProcessByDefinitionCmd(command.processId, variables)).join()
        } catch (_: ProcessAlreadyStarted) {
            log.info("The process of {} runs already, an earlier attempt started it", command.businessKey)
        }
    }

    private fun correlate(command: EngineCommand.SendMessage, record: OutboxRecordMetadata) {
        val messageId = mapOf(CommonRestrictions.MESSAGE_ID to checkNotNull(record.recordId))
        messages.correlateMessage(
            CorrelateMessageCmd(command.messageName, command.variables, Correlation.withKey(command.businessKey), messageId),
        ).join()
    }

    private fun complete(command: EngineCommand.CompleteUserTask, record: OutboxRecordMetadata) {
        if (userTasks.completeUserTask(command.userTaskKey, command.variables)) return
        if (record.isRetry) {
            // Mostly an earlier attempt completed the task, and only its answer got lost.
            log.info("User task {} of {} is gone, an earlier attempt may have completed it", command.userTaskKey, command.businessKey)
        } else {
            // namastack counts no failure if Camunda took the completion but the record could not be deleted afterwards.
            log.warn(
                "User task {} of {} is gone: completed or canceled elsewhere, or completed by an attempt whose record was not deleted",
                command.userTaskKey, command.businessKey,
            )
        }
    }

    /** The record stays FAILED and holds back the later commands of its process instance until a person looks at it. */
    @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
    fun giveUp(command: EngineCommand, failure: OutboxFailureContext) {
        log.error(
            "Gave up on {} of {} after {} attempts, its later commands wait for outbox record {}",
            command.javaClass.simpleName, command.businessKey, failure.failureCount, failure.recordId, failure.lastFailure,
        )
    }
}

/** An active process instance has this business ID already. */
class ProcessAlreadyStarted(businessKey: String) : RuntimeException("The process of $businessKey runs already.")

package io.miragon.tasklist.contract.provider

import dev.bpmcrafters.processengineapi.task.CompleteTaskCmd
import dev.bpmcrafters.processengineapi.task.UserTaskCompletionApi
import io.camunda.client.api.command.ClientHttpException
import io.camunda.client.api.command.ProblemException
import io.miragon.tasklist.contract.ValidationFailed

private val DENIAL = Regex("""Reason to deny: '(.*)'""", RegexOption.DOT_MATCHES_ALL)

/**
 * Completes a user task through the Process Engine API and translates Camunda's answer. The API defines no errors of
 * its own, so the answer comes from the Camunda exception that the C8 adapter passes on:
 * - 404 `NOT_FOUND`: the task is gone, because it was completed or canceled before → false
 * - 409 denied by a completing listener → [ValidationFailed] with the listener's reason
 * - anything else → Camunda's exception. The task may be completed all the same, for example after a 504 or without
 *   any answer, so send the completion again
 *
 * Camunda takes no part in the transaction of the application. If the completion comes with a change of its own data,
 * store both in one transaction and call this from an outbox after the commit, until it returns.
 */
fun UserTaskCompletionApi.completeUserTask(userTaskKey: String, variables: Map<String, Any?> = emptyMap()): Boolean =
    try {
        completeTask(CompleteTaskCmd(userTaskKey, variables)).join()
        true
    } catch (e: RuntimeException) {
        // The C8 adapter throws Camunda's exception right away; an adapter that answers later fails the future with it.
        val answer = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<ClientHttpException>().firstOrNull() ?: throw e
        // A proxy in front of Camunda answers 404 as well, for example while Camunda is down.
        val gone = (answer as? ProblemException)?.details()?.title == "NOT_FOUND"
        if (!gone) throw answer.denialReason()?.let { ValidationFailed(it) } ?: answer
        false
    }

/** The reason a user task listener gave when it denied a command, from Camunda's 409 answer. */
fun ClientHttpException.denialReason(): String? =
    DENIAL.find(problemDetail())?.groupValues?.get(1)

/** The detail of Camunda's problem answer, or the plain message. */
fun ClientHttpException.problemDetail(): String =
    (this as? ProblemException)?.details()?.detail ?: message.orEmpty()

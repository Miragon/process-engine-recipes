package io.miragon.tasklist.contract

/** Body of the draft and completion calls: the verified context plus what the user entered. */
data class TaskSubmission(
    val context: TaskContext,
    val data: Map<String, Any?>,
)

data class StartFormDescriptor(
    val id: String,
    val formRef: String,
    val label: String,
    val description: String? = null,
)

data class StartFormRequest(
    val user: UserContext,
)

data class StartSubmission(
    val user: UserContext,
    val data: Map<String, Any?>,
)

/** The business ID of the process instance the form starts. The tasklist finds the first task of the process by it. */
data class StartResult(
    val businessId: String,
)

/**
 * How a completion ended.
 *
 * [COMPLETED]: the task is completed. That takes an application that stores nothing of its own with the completion, or
 * an engine that shares its transaction.
 *
 * [PENDING]: the application has stored the completion, and the engine completes the task next.
 */
enum class CompletionOutcome { COMPLETED, PENDING }

package io.miragon.miravelo.leasing.adapter.inbound.forms;

import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.UserName;

/**
 * What a task form submission brings besides the values.
 *
 * @param taskKey the task the submission completes
 * @param user the signed-in user
 */
public record TaskFormInput(TaskKey taskKey, UserName user) {}

package io.miragon.miravelo.leasing.application.service;

import io.miragon.miravelo.leasing.domain.TaskKey;

/** No open task with this key for the user's roles: completed meanwhile, or meant for other roles. */
public class TaskNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TaskNotFoundException(final TaskKey key) {
        super("No open task " + key + " for your roles");
    }
}

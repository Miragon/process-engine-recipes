package io.miragon.miravelo.leasing.application.domain;

public class StepNotOpenException extends RuntimeException {

    public StepNotOpenException(String step, String applicationId) {
        super("Application " + applicationId + " is not waiting for " + step);
    }
}

package io.miragon.miravelo.leasing.application.domain;

public class ApplicationNotFoundException extends RuntimeException {

    public ApplicationNotFoundException(String applicationId) {
        super("No leasing application " + applicationId);
    }
}

package io.miragon.miravelo.leasing;

import io.camunda.client.annotation.Deployment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * MiraVelo's bike leasing application: the own job workers in {@code worker/}. The REST tasks of the models run in
 * the connectors of Camunda, which read the base URL and token of the credit check service from cluster secrets.
 */
@SpringBootApplication
@Deployment(resources = "classpath*:/bpmn/**/*.bpmn")
public class LeasingApplication {

    public static void main(final String[] args) {
        SpringApplication.run(LeasingApplication.class, args);
    }
}

package io.miragon.miravelo.leasing;

import io.camunda.client.annotation.Deployment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** MiraVelo's leasing back office: deploys the process with its forms and serves its user tasks to its own users. */
@SpringBootApplication
@Deployment(resources = {"classpath*:/bpmn/*.bpmn", "classpath*:/bpmn/*.form"})
public class LeasingBackendApplication {

    public static void main(final String[] args) {
        SpringApplication.run(LeasingBackendApplication.class, args);
    }
}

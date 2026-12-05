package io.miragon.miravelo.damage;

import io.camunda.client.annotation.Deployment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
@Deployment(resources = {"classpath*:/bpmn/*.bpmn", "classpath*:/bpmn/*.form"})
public class DamageReportApplication {

    public static void main(String[] args) {
        SpringApplication.run(DamageReportApplication.class, args);
    }
}

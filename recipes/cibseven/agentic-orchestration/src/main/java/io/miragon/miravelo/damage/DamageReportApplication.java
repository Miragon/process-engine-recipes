package io.miragon.miravelo.damage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DamageReportApplication {

    public static void main(String[] args) {
        SpringApplication.run(DamageReportApplication.class, args);
    }
}

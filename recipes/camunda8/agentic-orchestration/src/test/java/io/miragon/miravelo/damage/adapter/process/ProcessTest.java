package io.miragon.miravelo.damage.adapter.process;

import io.camunda.process.test.api.CamundaSpringProcessTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Starts the application against a Camunda engine in a container, with the AI Agent connector pointed at {@link FakeLlm} and the own worker on {@code FakeDamageTriage}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {"llm.ollama.api-key=test-key", "llm.ollama.model=test-model"})
@ActiveProfiles("fake")
@CamundaSpringProcessTest
@ContextConfiguration(initializers = FakeLlm.class)
@interface ProcessTest {
}

package io.miragon.miravelo.damage.adapter.process;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Starts the application with the job executor off, the AI Agent connector pointed at {@link FakeLlm} and the own delegate on {@code FakeDamageTriage}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@ActiveProfiles({"test", "fake"})
@ContextConfiguration(initializers = FakeLlm.class)
@interface ProcessTest {
}

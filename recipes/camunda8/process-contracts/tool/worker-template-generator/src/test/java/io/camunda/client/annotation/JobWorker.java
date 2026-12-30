package io.camunda.client.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A stand-in for Camunda's job worker annotation, under the name the generator resolves at run time.
 *
 * <p>The plugin reads {@code io.camunda.client.annotation.JobWorker} reflectively so that it needs no dependency
 * on the Camunda client. Declaring it here is therefore not a mock of something else — it is exactly the contract
 * the generator relies on, and it keeps the plugin's tests free of the whole client.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface JobWorker {

    String type() default "";
}

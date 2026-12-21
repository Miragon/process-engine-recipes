package io.miragon.miravelo.templates.worker;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import io.camunda.connector.generator.api.GeneratorConfiguration.ConnectorElementType;
import io.camunda.connector.generator.dsl.ElementTemplate.ElementTypeWrapper;
import io.camunda.connector.generator.dsl.ElementTemplateCategory;
import io.camunda.connector.generator.dsl.ElementTemplateBuilder;
import io.camunda.connector.generator.dsl.Engines;
import io.camunda.connector.generator.dsl.HiddenProperty;
import io.camunda.connector.generator.dsl.Property;
import io.camunda.connector.generator.dsl.PropertyBinding.MessageProperty;
import io.camunda.connector.generator.dsl.PropertyBinding.ZeebeSubscriptionProperty;
import io.camunda.connector.generator.dsl.PropertyBuilder;
import io.camunda.connector.generator.dsl.PropertyConstraints;
import io.camunda.connector.generator.dsl.PropertyGroup;
import io.camunda.connector.generator.dsl.StringProperty;
import io.camunda.connector.generator.java.annotation.BpmnType;
import io.camunda.connector.generator.java.annotation.ElementTemplate;
import io.camunda.connector.generator.java.annotation.FeelMode;
import io.camunda.connector.generator.java.json.ElementTemplateModule;
import io.camunda.connector.generator.java.util.TemplateGenerationContext;
import io.camunda.connector.generator.java.util.TemplatePropertiesUtil;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Turns annotated job workers into element templates.
 *
 * <p>Give it the directory of compiled classes; it returns one template per worker and element, as the JSON the
 * modeler reads. Writing them is the caller's business, which keeps this class testable without a file system.
 *
 * <p>A worker is any class annotated with {@link ElementTemplate} that has a method annotated with Camunda's
 * {@code @JobWorker}. The job type comes from that method, the modeler properties from the annotation's
 * {@code inputDataClass}, and the BPMN elements from {@link WorkerElements} (a service task when absent).
 *
 * <p>What it emits is what a job worker honours: the job type as a hidden property and the inputs. The output,
 * error and retry groups of a connector template are left out — no connector runtime evaluates them.
 */
public final class ElementTemplateGenerator {

    /** Camunda's job worker annotation, read by name: the generator needs no dependency on the client. */
    public static final String JOB_WORKER_ANNOTATION = "io.camunda.client.annotation.JobWorker";

    private static final ObjectWriter WRITER = new ObjectMapper()
            .registerModule(new ElementTemplateModule())
            .writer(new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter().withLinefeed("\n")));

    /** The context the SDK's property extraction needs; only the job type of it ends up in the template. */
    private static final ConnectorElementType PROPERTY_CONTEXT =
            new ConnectorElementType(Set.of(BpmnType.TASK), BpmnType.SERVICE_TASK, null, null);

    private final ClassLoader classLoader;

    public ElementTemplateGenerator(final ClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    /** One generated template: the file it belongs in and its JSON, newline-terminated. */
    public record Template(String fileName, String json) {}

    /** Every template of every worker below the given directory of compiled classes, in a stable order. */
    public List<Template> generate(final Path classesDirectory) {
        final List<Template> templates = new ArrayList<>();
        for (final Class<?> worker : workersIn(classesDirectory)) {
            templates.addAll(templatesFor(worker));
        }
        return templates;
    }

    /** The templates of one annotated class: one per element it serves. */
    public List<Template> templatesFor(final Class<?> worker) {
        final MessageTemplate message = worker.getAnnotation(MessageTemplate.class);
        if (message != null) {
            return List.of(new Template(fileName(worker, null, false), json(messageTemplate(worker, message))));
        }
        final List<WorkerElement> elements = elementsOf(worker);
        final boolean suffixed = elements.size() > 1;
        return elements.stream()
                .map(element ->
                        new Template(fileName(worker, element, suffixed), json(template(worker, element, suffixed))))
                .toList();
    }

    /** Every compiled class that carries @ElementTemplate, ordered by name so a build is reproducible. */
    List<Class<?>> workersIn(final Path classesDirectory) {
        if (!Files.isDirectory(classesDirectory)) {
            throw new IllegalArgumentException("Not a directory of compiled classes: " + classesDirectory);
        }
        try (Stream<Path> files = Files.walk(classesDirectory)) {
            return files.filter(path -> path.toString().endsWith(".class"))
                    .map(path -> className(classesDirectory, path))
                    .map(this::load)
                    .filter(type -> type.isAnnotationPresent(ElementTemplate.class))
                    .sorted(Comparator.comparing(Class::getName))
                    .toList();
        } catch (final IOException e) {
            throw new UncheckedIOException("Cannot read " + classesDirectory, e);
        }
    }

    private static String className(final Path classes, final Path file) {
        final String relative = classes.relativize(file).toString();
        return relative.substring(0, relative.length() - ".class".length()).replace(java.io.File.separatorChar, '.');
    }

    private Class<?> load(final String name) {
        try {
            return Class.forName(name, false, classLoader);
        } catch (final ClassNotFoundException | NoClassDefFoundError e) {
            throw new IllegalStateException("Cannot load " + name, e);
        }
    }

    /** The elements a worker declares, or a service task when it declares none. */
    static List<WorkerElement> elementsOf(final Class<?> worker) {
        final WorkerElements declared = worker.getAnnotation(WorkerElements.class);
        if (declared == null || declared.value().length == 0) {
            return List.of(WorkerElement.SERVICE_TASK);
        }
        return Arrays.stream(declared.value()).distinct().sorted().toList();
    }

    private io.camunda.connector.generator.dsl.ElementTemplate template(
            final Class<?> worker, final WorkerElement element, final boolean suffixed) {
        final ElementTemplate annotation = worker.getAnnotation(ElementTemplate.class);
        final String jobType = jobType(worker);

        final TemplateGenerationContext context =
                new TemplateGenerationContext.Outbound(jobType, Set.of(PROPERTY_CONTEXT));
        final List<PropertyBuilder> properties = new ArrayList<>();
        for (final Class<?> inputDataClass : annotation.inputDataClass()) {
            properties.addAll(TemplatePropertiesUtil.extractTemplatePropertiesFromType(inputDataClass, context));
        }

        final var built = ElementTemplateBuilder.createOutbound()
                .id(suffixed ? annotation.id() + ":" + element.shortId() : annotation.id())
                .name(suffixed ? annotation.name() + " (" + element.label() + ")" : annotation.name())
                .version(annotation.version())
                .type(jobType, false)
                .appliesTo(BpmnType.TASK)
                .elementType(BpmnType.SERVICE_TASK)
                .engines(annotation.engineVersion().isBlank() ? null : new Engines(annotation.engineVersion()))
                .description(annotation.description().isBlank() ? null : annotation.description())
                .propertyGroups(groups(properties))
                .build();

        // The builder only speaks BpmnType, which has no constant for a business rule task. On the record both
        // fields are plain strings, so the element the worker really serves is set here.
        return new io.camunda.connector.generator.dsl.ElementTemplate(
                built.id(),
                built.name(),
                built.version(),
                built.category(),
                built.documentationRef(),
                built.engines(),
                built.description(),
                built.keywords(),
                element.appliesTo(),
                new ElementTypeWrapper(element.elementType(), element.eventDefinition(), null),
                built.groups(),
                built.properties(),
                built.icon(),
                built.steps(),
                built.presets(),
                built.configurationTemplates());
    }

    /**
     * A message event template.
     *
     * <p>The message **name** is hidden and fixed: it is the contract between whoever publishes the message and
     * the engine that matches it, and it belongs to the code. The **correlation key** is not — it is a FEEL
     * expression over the process's own variables, so the template only insists that one exists and offers the
     * declared value as a default, the way Camunda's own inbound templates do.
     */
    private io.camunda.connector.generator.dsl.ElementTemplate messageTemplate(
            final Class<?> type, final MessageTemplate message) {
        final ElementTemplate annotation = type.getAnnotation(ElementTemplate.class);
        final MessageElement element = message.element();
        if (message.name().isBlank()) {
            throw new IllegalStateException(type.getName() + " declares @MessageTemplate without a message name");
        }
        if (!element.correlationKeyRequired() && !message.correlationKey().isBlank()) {
            throw new IllegalStateException(type.getName() + " declares a " + element.label()
                    + ", which starts an instance and therefore takes no correlationKey");
        }

        final List<Property> properties = new ArrayList<>();
        properties.add(HiddenProperty.builder()
                .binding(MessageProperty.NAME)
                .value(message.name())
                .build());
        final List<PropertyGroup> groups = new ArrayList<>();
        if (element.correlationKeyRequired()) {
            final PropertyBuilder correlationKey = StringProperty.builder()
                    .id("correlationKey")
                    .label("Correlation key (process)")
                    .description("The FEEL expression the engine evaluates to find the instance of a message")
                    .group("correlation")
                    .feel(FeelMode.required)
                    .binding(ZeebeSubscriptionProperty.CORRELATION_KEY)
                    .constraints(PropertyConstraints.builder().notEmpty(true).build());
            if (!message.correlationKey().isBlank()) {
                correlationKey.value(message.correlationKey());
            }
            final PropertyGroup correlation = PropertyGroup.builder()
                    .id("correlation")
                    .label("Correlation")
                    .properties(correlationKey)
                    .build();
            groups.add(correlation);
            // A group only carries its label in the JSON; every property lives in the flat list, as the SDK's
            // own builder does it in propertyGroups().
            properties.addAll(correlation.properties());
        }

        return new io.camunda.connector.generator.dsl.ElementTemplate(
                annotation.id(),
                annotation.name(),
                annotation.version(),
                ElementTemplateCategory.CONNECTORS,
                null,
                annotation.engineVersion().isBlank() ? null : new Engines(annotation.engineVersion()),
                annotation.description().isBlank() ? null : annotation.description(),
                null,
                Set.of(element.appliesTo()),
                new ElementTypeWrapper(element.elementType(), element.eventDefinition(), null),
                groups,
                properties,
                null,
                null,
                null,
                null);
    }

    /** The groups the properties declare; everything ungrouped goes into one "Properties" group, as the SDK does. */
    private static List<PropertyGroup> groups(final List<PropertyBuilder> properties) {
        final List<PropertyGroup.PropertyGroupBuilder> declared = TemplatePropertiesUtil.groupProperties(properties);
        if (!declared.isEmpty()) {
            return declared.stream().map(PropertyGroup.PropertyGroupBuilder::build).toList();
        }
        return List.of(PropertyGroup.builder()
                .id("default")
                .label("Properties")
                .properties(properties.toArray(PropertyBuilder[]::new))
                .build());
    }

    /** The job type the worker registers for — the single source of truth, shared with the model. */
    String jobType(final Class<?> worker) {
        final Class<? extends Annotation> jobWorker = jobWorkerAnnotation();
        for (final Method method : worker.getDeclaredMethods()) {
            final Annotation annotation = method.getAnnotation(jobWorker);
            if (annotation == null) {
                continue;
            }
            final String type = invokeType(jobWorker, annotation);
            if (!type.isBlank()) {
                return type;
            }
        }
        throw new IllegalStateException(
                worker.getName() + " carries @ElementTemplate but no @JobWorker method with a type");
    }

    @SuppressWarnings("unchecked")
    private Class<? extends Annotation> jobWorkerAnnotation() {
        try {
            return (Class<? extends Annotation>) Class.forName(JOB_WORKER_ANNOTATION, false, classLoader);
        } catch (final ClassNotFoundException e) {
            throw new IllegalStateException(
                    JOB_WORKER_ANNOTATION + " is not on the classpath; add the Camunda Spring Boot starter", e);
        }
    }

    private static String invokeType(final Class<? extends Annotation> jobWorker, final Annotation annotation) {
        try {
            return (String) jobWorker.getMethod("type").invoke(annotation);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read the type of " + JOB_WORKER_ANNOTATION, e);
        }
    }

    /** ValidateApplicationWorker -> validate-application.json; tied to the class, not to a label. */
    static String fileName(final Class<?> worker, final WorkerElement element, final boolean suffixed) {
        final String name = worker.getSimpleName().replaceAll("(Worker|Message)$", "")
                + (suffixed ? "-" + element.shortId() : "");
        return name.replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase() + ".json";
    }

    private static String json(final io.camunda.connector.generator.dsl.ElementTemplate template) {
        try {
            return WRITER.writeValueAsString(template) + "\n";
        } catch (final IOException e) {
            throw new UncheckedIOException("Cannot serialize " + template.id(), e);
        }
    }
}

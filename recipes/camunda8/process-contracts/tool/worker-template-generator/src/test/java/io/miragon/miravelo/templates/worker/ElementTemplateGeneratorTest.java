package io.miragon.miravelo.templates.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.miragon.miravelo.templates.worker.ElementTemplateGenerator.Template;
import io.miragon.miravelo.templates.worker.fixture.Workers;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class ElementTemplateGeneratorTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ElementTemplateGenerator generator =
            new ElementTemplateGenerator(ElementTemplateGeneratorTest.class.getClassLoader());

    private JsonNode onlyTemplateOf(final Class<?> worker) {
        final List<Template> templates = generator.templatesFor(worker);
        assertThat(templates).hasSize(1);
        return read(templates.getFirst());
    }

    private static JsonNode read(final Template template) {
        try {
            return MAPPER.readTree(template.json());
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Nested
    class A_worker_without_declared_elements {

        @Test
        void becomes_a_service_task_template() {
            final JsonNode template = onlyTemplateOf(Workers.DefaultWorker.class);

            assertThat(template.get("id").asText()).isEqualTo("io.miragon.test.Default.v1");
            assertThat(template.get("name").asText()).isEqualTo("Place order");
            assertThat(template.get("version").asInt()).isEqualTo(1);
            assertThat(template.get("description").asText()).isEqualTo("Places an order");
            assertThat(template.get("engines").get("camunda").asText()).isEqualTo("^8.10");
            // Applicable to a task that is already a service task and to one still undecided, so modelling can
            // stop at the element type.
            assertThat(template.get("appliesTo")).extracting(JsonNode::asText)
                    .containsExactlyInAnyOrder("bpmn:ServiceTask", "bpmn:Task");
            assertThat(template.get("elementType").get("value").asText()).isEqualTo("bpmn:ServiceTask");
            assertThat(template.get("elementType").has("eventDefinition")).isFalse();
        }

        @Test
        void binds_the_job_type_of_its_JobWorker_method_as_a_hidden_property() {
            final JsonNode properties = onlyTemplateOf(Workers.DefaultWorker.class).get("properties");

            final JsonNode jobType = properties.get(0);
            assertThat(jobType.get("type").asText()).isEqualTo("Hidden");
            assertThat(jobType.get("value").asText()).isEqualTo("test:place-order:1");
            assertThat(jobType.get("binding").get("type").asText()).isEqualTo("zeebe:taskDefinition");
            assertThat(jobType.get("binding").get("property").asText()).isEqualTo("type");
        }

        @Test
        void turns_every_record_component_into_an_input() {
            final JsonNode properties = onlyTemplateOf(Workers.DefaultWorker.class).get("properties");

            final JsonNode orderId = properties.get(1);
            assertThat(orderId.get("label").asText()).isEqualTo("Order id");
            assertThat(orderId.get("feel").asText()).isEqualTo("required");
            assertThat(orderId.get("optional").asBoolean()).isFalse();
            assertThat(orderId.get("binding").get("type").asText()).isEqualTo("zeebe:input");
            assertThat(orderId.get("binding").get("name").asText()).isEqualTo("orderId");

            assertThat(properties.get(2).get("optional").asBoolean()).isTrue();
        }

        @Test
        void emits_nothing_a_job_worker_would_not_honour() {
            final JsonNode template = onlyTemplateOf(Workers.DefaultWorker.class);

            final List<String> bindings = template.findValuesAsText("type");
            assertThat(template.toString())
                    .doesNotContain("resultExpression")
                    .doesNotContain("resultVariable")
                    .doesNotContain("errorExpression")
                    .doesNotContain("retryBackoff")
                    .doesNotContain("elementTemplateId");
            assertThat(bindings).contains("zeebe:taskDefinition", "zeebe:input");
        }

        @Test
        void is_named_after_its_class_not_after_its_label() {
            assertThat(generator.templatesFor(Workers.DefaultWorker.class).getFirst().fileName())
                    .isEqualTo("default.json");
        }
    }

    @Nested
    class A_worker_with_one_declared_element {

        @Test
        void is_applied_to_that_element() {
            final JsonNode template = onlyTemplateOf(Workers.SendTaskWorker.class);

            assertThat(template.get("appliesTo")).extracting(JsonNode::asText)
                    .containsExactlyInAnyOrder("bpmn:SendTask", "bpmn:Task");
            assertThat(template.get("elementType").get("value").asText()).isEqualTo("bpmn:SendTask");
            assertThat(template.get("id").asText()).isEqualTo("io.miragon.test.Send.v1");
            assertThat(template.get("version").asInt()).isEqualTo(2);
        }

        @Test
        void carries_an_event_definition_when_the_element_is_a_message_event() {
            final JsonNode template = onlyTemplateOf(Workers.MessageThrowWorker.class);

            assertThat(template.get("elementType").get("value").asText()).isEqualTo("bpmn:IntermediateThrowEvent");
            assertThat(template.get("elementType").get("eventDefinition").asText())
                    .isEqualTo("bpmn:MessageEventDefinition");
        }

        @Test
        void covers_the_business_rule_task_the_SDK_vocabulary_cannot_express() {
            final JsonNode template = onlyTemplateOf(Workers.BusinessRuleWorker.class);

            assertThat(template.get("appliesTo")).extracting(JsonNode::asText)
                    .containsExactlyInAnyOrder("bpmn:BusinessRuleTask", "bpmn:Task");
            assertThat(template.get("elementType").get("value").asText()).isEqualTo("bpmn:BusinessRuleTask");
        }
    }

    @Nested
    class A_worker_with_several_declared_elements {

        @Test
        void gets_one_template_per_element() {
            final List<Template> templates = generator.templatesFor(Workers.MultiElementWorker.class);

            assertThat(templates).extracting(Template::fileName)
                    .containsExactly("multi-element-service-task.json", "multi-element-message-end-event.json");
        }

        @Test
        void suffixes_the_id_and_the_name_so_both_stay_unique() {
            final List<JsonNode> templates =
                    generator.templatesFor(Workers.MultiElementWorker.class).stream()
                            .map(ElementTemplateGeneratorTest::read)
                            .toList();

            assertThat(templates).extracting(t -> t.get("id").asText())
                    .containsExactly("io.miragon.test.Multi.v1:ServiceTask", "io.miragon.test.Multi.v1:MessageEndEvent");
            assertThat(templates).extracting(t -> t.get("name").asText())
                    .containsExactly("Deliver (Service Task)", "Deliver (Message End Event)");
        }
    }

    @Nested
    class Every_element_a_job_worker_can_serve {

        @ParameterizedTest
        @EnumSource(WorkerElement.class)
        void has_an_element_type_and_is_applicable_to_it(final WorkerElement element) {
            assertThat(element.elementType()).startsWith("bpmn:");
            assertThat(element.appliesTo()).isNotEmpty().allSatisfy(type -> assertThat(type).startsWith("bpmn:"));
            assertThat(element.appliesTo()).contains(element.elementType());
            assertThat(element.shortId()).isNotBlank();
            assertThat(element.label()).isNotBlank();
        }

        @ParameterizedTest
        @EnumSource(WorkerElement.class)
        void can_also_be_applied_to_an_undecided_task_when_it_is_an_activity(final WorkerElement element) {
            final boolean event = element.elementType().endsWith("Event");
            assertThat(element.appliesTo().contains("bpmn:Task")).isNotEqualTo(event);
        }

        @Test
        void is_one_of_the_six_camunda_accepts_a_task_definition_on() {
            assertThat(WorkerElement.values()).extracting(WorkerElement::elementType)
                    .containsExactlyInAnyOrder(
                            "bpmn:ServiceTask",
                            "bpmn:SendTask",
                            "bpmn:ScriptTask",
                            "bpmn:BusinessRuleTask",
                            "bpmn:IntermediateThrowEvent",
                            "bpmn:EndEvent");
        }
    }

    @Nested
    class Scanning_a_directory_of_compiled_classes {

        @Test
        void finds_every_annotated_worker_and_ignores_the_rest(@TempDir final Path classes) throws IOException {
            copyClass(classes, Workers.DefaultWorker.class);
            copyClass(classes, Workers.SendTaskWorker.class);
            copyClass(classes, Workers.NotAWorker.class);

            assertThat(generator.generate(classes)).extracting(Template::fileName)
                    .containsExactly("default.json", "send-task.json");
        }

        @Test
        void returns_nothing_when_no_class_is_annotated(@TempDir final Path classes) throws IOException {
            copyClass(classes, Workers.NotAWorker.class);

            assertThat(generator.generate(classes)).isEmpty();
        }

        @Test
        void refuses_a_directory_that_does_not_exist(@TempDir final Path classes) {
            assertThatThrownBy(() -> generator.generate(classes.resolve("absent")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Not a directory of compiled classes");
        }

        /** Copies one compiled class into the directory, under its package path. */
        private void copyClass(final Path classes, final Class<?> type) throws IOException {
            final String resource = type.getName().replace('.', '/') + ".class";
            final Path target = classes.resolve(resource);
            Files.createDirectories(target.getParent());
            try (var in = type.getClassLoader().getResourceAsStream(resource)) {
                assertThat(in).as(resource).isNotNull();
                Files.write(target, in.readAllBytes());
            }
        }
    }

    @Nested
    class A_message_event {

        @Test
        void fixes_the_message_name_the_engine_matches_a_published_message_against() {
            final JsonNode template = onlyTemplateOf(Workers.OrderReceivedMessage.class);

            assertThat(template.get("appliesTo")).singleElement().hasToString("\"bpmn:StartEvent\"");
            assertThat(template.get("elementType").get("value").asText()).isEqualTo("bpmn:StartEvent");
            assertThat(template.get("elementType").get("eventDefinition").asText())
                    .isEqualTo("bpmn:MessageEventDefinition");

            final JsonNode name = template.get("properties").get(0);
            assertThat(name.get("type").asText()).isEqualTo("Hidden");
            assertThat(name.get("value").asText()).isEqualTo("test.orderReceived");
            assertThat(name.get("binding").get("type").asText()).isEqualTo("bpmn:Message#property");
            assertThat(name.get("binding").get("name").asText()).isEqualTo("name");
        }

        @Test
        void needs_no_correlation_key_when_it_starts_an_instance() {
            assertThat(onlyTemplateOf(Workers.OrderReceivedMessage.class).get("properties")).hasSize(1);
        }

        @Test
        void leaves_the_correlation_key_to_the_modeler_but_insists_on_one() {
            final JsonNode template = onlyTemplateOf(Workers.ContractSignedMessage.class);

            assertThat(template.get("elementType").get("value").asText())
                    .isEqualTo("bpmn:IntermediateCatchEvent");
            final JsonNode key = template.get("properties").get(1);
            // Visible, not Hidden: the correlation key is a FEEL expression over the process's own variables.
            assertThat(key.get("type").asText()).isEqualTo("String");
            assertThat(key.get("feel").asText()).isEqualTo("required");
            assertThat(key.get("constraints").get("notEmpty").asBoolean()).isTrue();
            assertThat(key.get("binding").get("type").asText())
                    .isEqualTo("bpmn:Message#zeebe:subscription#property");
            assertThat(key.get("binding").get("name").asText()).isEqualTo("correlationKey");
        }

        @Test
        void offers_the_declared_correlation_key_as_a_default() {
            assertThat(onlyTemplateOf(Workers.ContractSignedMessage.class)
                            .get("properties").get(1).get("value").asText())
                    .isEqualTo("=orderId");
        }

        @Test
        void leaves_the_default_out_when_the_code_declares_none() {
            assertThat(onlyTemplateOf(Workers.ParcelScannedMessage.class)
                            .get("properties").get(1).has("value"))
                    .isFalse();
        }

        @Test
        void carries_no_job_type_because_there_is_no_job() {
            assertThat(onlyTemplateOf(Workers.ContractSignedMessage.class).toString())
                    .doesNotContain("zeebe:taskDefinition")
                    .doesNotContain("inbound.type");
        }

        @Test
        void is_named_after_its_class_without_the_Message_suffix() {
            assertThat(generator.templatesFor(Workers.OrderReceivedMessage.class).getFirst().fileName())
                    .isEqualTo("order-received.json");
        }

        @Test
        void is_refused_when_a_start_event_names_a_correlation_key_it_cannot_use() {
            assertThatThrownBy(() -> generator.templatesFor(Workers.StartEventWithCorrelationKey.class))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Message Start Event")
                    .hasMessageContaining("takes no correlationKey");
        }
    }

    @Nested
    class A_worker_the_generator_cannot_use {

        @Test
        void is_named_together_with_what_it_is_missing() {
            assertThatThrownBy(() -> generator.templatesFor(Workers.WorkerWithoutJobType.class))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("WorkerWithoutJobType")
                    .hasMessageContaining("no @JobWorker method with a type");
        }
    }

    @Nested
    class The_output {

        @Test
        void is_the_same_on_every_run_so_the_build_stays_reproducible() {
            assertThat(generator.templatesFor(Workers.DefaultWorker.class))
                    .isEqualTo(generator.templatesFor(Workers.DefaultWorker.class));
        }

        @Test
        void ends_with_a_newline_so_the_files_are_diff_friendly() {
            assertThat(generator.templatesFor(Workers.DefaultWorker.class).getFirst().json()).endsWith("}\n");
        }

        @Test
        void keeps_a_worker_without_inputs_to_its_job_type() {
            final JsonNode template = onlyTemplateOf(Workers.NoInputWorker.class);

            assertThat(template.get("properties")).hasSize(1);
            assertThat(template.get("properties").get(0).get("binding").get("type").asText())
                    .isEqualTo("zeebe:taskDefinition");
        }
    }
}

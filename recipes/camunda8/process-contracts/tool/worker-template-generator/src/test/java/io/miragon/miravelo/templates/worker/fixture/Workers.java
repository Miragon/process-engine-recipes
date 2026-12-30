package io.miragon.miravelo.templates.worker.fixture;

import io.camunda.client.annotation.JobWorker;
import io.camunda.connector.generator.java.annotation.ElementTemplate;
import io.camunda.connector.generator.java.annotation.FeelMode;
import io.camunda.connector.generator.java.annotation.TemplateProperty;
import io.miragon.miravelo.templates.worker.MessageElement;
import io.miragon.miravelo.templates.worker.MessageTemplate;
import io.miragon.miravelo.templates.worker.WorkerElement;
import io.miragon.miravelo.templates.worker.WorkerElements;

/** The worker shapes the generator is tested against. */
public final class Workers {

    private Workers() {}

    public record Order(
            @TemplateProperty(label = "Order id", feel = FeelMode.required) String orderId,
            @TemplateProperty(label = "Amount", optional = true) String amount) {}

    /** Declares nothing: the default is a service task. */
    @ElementTemplate(
            id = "io.miragon.test.Default.v1",
            name = "Place order",
            version = 1,
            engineVersion = "^8.10",
            description = "Places an order",
            inputDataClass = Order.class)
    public static class DefaultWorker {
        @JobWorker(type = "test:place-order:1")
        public void handle() {}
    }

    /** One non-default element. */
    @ElementTemplate(id = "io.miragon.test.Send.v1", name = "Notify", version = 2, inputDataClass = Order.class)
    @WorkerElements(WorkerElement.SEND_TASK)
    public static class SendTaskWorker {
        @JobWorker(type = "test:notify:1")
        public void handle() {}
    }

    /** A message event, which needs an event definition in the template. */
    @ElementTemplate(id = "io.miragon.test.Throw.v1", name = "Announce", version = 1, inputDataClass = Order.class)
    @WorkerElements(WorkerElement.MESSAGE_THROW_EVENT)
    public static class MessageThrowWorker {
        @JobWorker(type = "test:announce:1")
        public void handle() {}
    }

    /** The element type the SDK's BpmnType cannot express. */
    @ElementTemplate(id = "io.miragon.test.Rule.v1", name = "Rate", version = 1, inputDataClass = Order.class)
    @WorkerElements(WorkerElement.BUSINESS_RULE_TASK)
    public static class BusinessRuleWorker {
        @JobWorker(type = "test:rate:1")
        public void handle() {}
    }

    /** Several elements: one template each, with suffixed ids, names and file names. */
    @ElementTemplate(id = "io.miragon.test.Multi.v1", name = "Deliver", version = 1, inputDataClass = Order.class)
    @WorkerElements({WorkerElement.SERVICE_TASK, WorkerElement.MESSAGE_END_EVENT})
    public static class MultiElementWorker {
        @JobWorker(type = "test:deliver:1")
        public void handle() {}
    }

    /** No inputs at all. */
    @ElementTemplate(id = "io.miragon.test.NoInput.v1", name = "Ping", version = 1)
    public static class NoInputWorker {
        @JobWorker(type = "test:ping:1")
        public void handle() {}
    }

    /** Annotated as a template but without a job worker method — a mistake the generator has to name. */
    @ElementTemplate(id = "io.miragon.test.Broken.v1", name = "Broken", version = 1, inputDataClass = Order.class)
    public static class WorkerWithoutJobType {
        public void handle() {}
    }

    /** A message start event: the engine starts an instance from the message name alone. */
    @ElementTemplate(id = "io.miragon.test.Start.v1", name = "Order received", version = 1, engineVersion = "^8.10")
    @MessageTemplate(name = "test.orderReceived")
    public static class OrderReceivedMessage {}

    /** A message the engine has to correlate to a running instance. */
    @ElementTemplate(id = "io.miragon.test.Signed.v1", name = "Contract signed", version = 3)
    @MessageTemplate(
            name = "test.contractSigned",
            element = MessageElement.MESSAGE_CATCH_EVENT,
            correlationKey = "=orderId")
    public static class ContractSignedMessage {}

    /** A correlating message that leaves the key to the modeler. */
    @ElementTemplate(id = "io.miragon.test.NoKey.v1", name = "Parcel scanned", version = 1)
    @MessageTemplate(name = "test.parcelScanned", element = MessageElement.MESSAGE_BOUNDARY_EVENT)
    public static class ParcelScannedMessage {}

    /** A start event needs no correlation key, so naming one is a mistake worth reporting. */
    @ElementTemplate(id = "io.miragon.test.StartKey.v1", name = "Broken", version = 1)
    @MessageTemplate(name = "test.broken", correlationKey = "=orderId")
    public static class StartEventWithCorrelationKey {}

    /** Not a worker at all: the generator must ignore it. */
    public static class NotAWorker {
        @JobWorker(type = "test:ignored:1")
        public void handle() {}
    }
}

package io.miragon.miravelo.leasing.adapter.inbound.forms;

import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormDispatcher;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.UserName;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * One dispatcher for the forms of start events, one for the forms of user tasks, each with every handler of its kind.
 * Binding uses the JSON mapper of the application: the generated option enums bind through their option values.
 */
@Configuration
class FormDispatcherConfiguration {

    @Bean
    FormDispatcher<UserName, LeasingApplication> startForms(
            final List<StartFormHandler<?>> handlers, final JsonMapper json) {
        return new FormDispatcher<>(handlers, json::convertValue);
    }

    @Bean
    FormDispatcher<TaskFormInput, Void> taskForms(final List<TaskFormHandler<?>> handlers, final JsonMapper json) {
        return new FormDispatcher<>(handlers, json::convertValue);
    }
}

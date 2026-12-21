package io.miragon.miravelo.leasing.adapter.inbound.forms;

import static org.assertj.core.api.Assertions.assertThat;

import io.miragon.miravelo.formsbackendvalidation.runtime.links.FormHandlerCoverage;
import io.miragon.miravelo.formsbackendvalidation.runtime.links.FormLink;
import io.miragon.miravelo.formsbackendvalidation.runtime.links.FormLinks;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormHandler;
import io.miragon.miravelo.leasing.adapter.inbound.rest.WebTest;
import io.miragon.miravelo.leasing.config.Role;
import io.miragon.miravelo.leasing.domain.CandidateGroup;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * The gate between the models and the backend: every start event and user task with a form has exactly one handler
 * with its contract, and every candidate group of a user task is a role of the backend. A new user task with a form
 * fails the build until its handler is written.
 */
class FormHandlerCoverageTest extends WebTest {

    private static final Pattern CANDIDATE_GROUPS = Pattern.compile("candidateGroups=\"([^\"]*)\"");

    @Autowired
    private List<FormHandler<?, ?, ?>> handlers;

    @Test
    void everyLinkedFormHasItsHandler() throws IOException {
        final List<FormLink> links = new ArrayList<>();
        for (final Resource model : models()) {
            try (InputStream bpmn = model.getInputStream()) {
                links.addAll(FormLinks.read(bpmn));
            }
        }

        assertThat(links).hasSize(2);
        assertThat(FormHandlerCoverage.violations(links, handlers)).isEmpty();
    }

    @Test
    void everyCandidateGroupIsARole() throws IOException {
        for (final Resource model : models()) {
            final Matcher groups = CANDIDATE_GROUPS.matcher(model.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
            while (groups.find()) {
                for (final String group : groups.group(1).split(",")) {
                    assertThat(Role.ofCandidateGroup(new CandidateGroup(group.trim())))
                            .as("role of candidate group %s", group)
                            .isPresent();
                }
            }
        }
    }

    private static Resource[] models() throws IOException {
        return new PathMatchingResourcePatternResolver().getResources("classpath*:/bpmn/*.bpmn");
    }
}

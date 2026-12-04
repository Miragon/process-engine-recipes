package io.miragon.miravelo.damage.adapter.outbound;

import io.miragon.miravelo.damage.adapter.outbound.fake.FakeNextStepAdvisor;
import io.miragon.miravelo.damage.adapter.outbound.llm.AnthropicProperties;
import io.miragon.miravelo.damage.adapter.outbound.llm.LlmAdvisorConfiguration;
import io.miragon.miravelo.damage.adapter.outbound.llm.OpenAiProperties;
import io.miragon.miravelo.damage.application.port.outbound.NextStepAdvisor;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class NextStepAdvisorProfilesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(LlmPropertiesConfiguration.class,
                    FakeNextStepAdvisor.class, LlmAdvisorConfiguration.class)
            .withPropertyValues(
                    "llm.openai.base-url=http://localhost/v1", "llm.openai.model=m", "llm.openai.api-key=k",
                    "llm.anthropic.base-url=http://localhost/v1/", "llm.anthropic.model=m", "llm.anthropic.api-key=k");

    @ParameterizedTest
    @CsvSource({
            "'', fakeNextStepAdvisor",
            "openai, openAiNextStepAdvisor",
            "anthropic, anthropicNextStepAdvisor",
    })
    void eachProfileActivatesExactlyOneAdvisor(String profile, String expectedAdvisor) {
        contextRunner.withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> assertThat(context.getBeanNamesForType(NextStepAdvisor.class))
                        .containsExactly(expectedAdvisor));
    }

    @Configuration
    @EnableConfigurationProperties({OpenAiProperties.class, AnthropicProperties.class})
    static class LlmPropertiesConfiguration {
    }
}

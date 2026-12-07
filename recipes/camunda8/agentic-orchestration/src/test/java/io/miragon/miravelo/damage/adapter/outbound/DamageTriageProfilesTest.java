package io.miragon.miravelo.damage.adapter.outbound;

import io.miragon.miravelo.damage.adapter.outbound.fake.FakeDamageTriage;
import io.miragon.miravelo.damage.adapter.outbound.llm.AnthropicProperties;
import io.miragon.miravelo.damage.adapter.outbound.llm.LlmDamageTriageConfiguration;
import io.miragon.miravelo.damage.adapter.outbound.llm.OllamaProperties;
import io.miragon.miravelo.damage.application.port.outbound.DamageTriage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class DamageTriageProfilesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(LlmPropertiesConfiguration.class,
                    FakeDamageTriage.class, LlmDamageTriageConfiguration.class)
            .withPropertyValues(
                    "llm.ollama.base-url=http://localhost/v1", "llm.ollama.model=m", "llm.ollama.api-key=k",
                    "llm.anthropic.base-url=http://localhost/v1/", "llm.anthropic.model=m", "llm.anthropic.api-key=k");

    @ParameterizedTest
    @CsvSource({
            "'', ollamaDamageTriage",
            "anthropic, anthropicDamageTriage",
            "fake, fakeDamageTriage",
            "'anthropic,fake', fakeDamageTriage",
    })
    void eachProfileActivatesExactlyOneTriage(String profile, String expectedTriage) {
        contextRunner.withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> assertThat(context.getBeanNamesForType(DamageTriage.class))
                        .containsExactly(expectedTriage));
    }

    @Configuration
    @EnableConfigurationProperties({OllamaProperties.class, AnthropicProperties.class})
    static class LlmPropertiesConfiguration {
    }
}

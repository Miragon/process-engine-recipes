package io.miragon.miravelo.leasing.adapter.inbound.rest;

import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The whole application without an engine: no deployment, no job workers, the engine ports mocked. One Spring context
 * for every web test.
 */
@SpringBootTest(
        properties = {
            "camunda.client.deployment.enabled=false",
            "camunda.client.worker.defaults.enabled=false",
            "springdoc.api-docs.enabled=true"
        })
@AutoConfigureMockMvc
public abstract class WebTest {

    @Autowired
    protected MockMvc mvc;

    @MockitoBean
    protected TaskInboxPort inbox;

    @MockitoBean
    protected LeasingProcessPort process;
}

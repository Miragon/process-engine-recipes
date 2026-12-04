package io.miragon.miravelo.leasing.application.service;

import io.miragon.miravelo.leasing.application.port.inbound.CheckCreditUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class CheckCreditService implements CheckCreditUseCase {

    private static final Logger log = LoggerFactory.getLogger(CheckCreditService.class);

    @Override
    public void checkCredit(String applicationId) {
        log.info("Credit of application {} checked", applicationId);
    }
}

package io.miragon.miravelo.damage.application.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ContractService {

    private static final Logger log = LoggerFactory.getLogger(ContractService.class);

    public String lookUpCoverage(String contractId) {
        log.info("Looking up the coverage of contract {}", contractId);
        return "Repairs up to 1000 EUR are covered. A replacement bike is covered when the bike cannot be repaired.";
    }
}

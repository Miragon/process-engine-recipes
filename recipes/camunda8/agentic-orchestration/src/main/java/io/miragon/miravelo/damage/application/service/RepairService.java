package io.miragon.miravelo.damage.application.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class RepairService {

    private static final Logger log = LoggerFactory.getLogger(RepairService.class);

    public String bookRepair(String contractId, String damageSummary) {
        log.info("Booking a repair for contract {}: {}", contractId, damageSummary);
        return "REPAIR-" + contractId;
    }
}

package io.miragon.miravelo.damage.application.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ReplacementBikeService {

    private static final Logger log = LoggerFactory.getLogger(ReplacementBikeService.class);

    public String orderReplacementBike(String contractId) {
        log.info("Ordering a replacement bike for contract {}", contractId);
        return "REPLACEMENT-" + contractId;
    }
}

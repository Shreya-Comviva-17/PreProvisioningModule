
package com.comviva.service;

import com.comviva.dto.PreProvKafkaRequest;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.entity.SimInventory;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.PreProvOutboxRepository;
import com.comviva.repository.PreProvRequestRepository;
import com.comviva.repository.SimInventoryRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@ApplicationScoped
public class PreProvPairingTransactionService {

    private final PreProvRequestRepository requestRepository;
    private final MsisdnInventoryRepository msisdnRepository;
    private final SimInventoryRepository simRepository;
    private final PreProvOutboxRepository outboxRepository;
    private final PreProvKafkaPayloadBuilder payloadBuilder;
    private final PreProvModuleConfigService configService;
    private final JsonMapper jsonMapper;
    private final PreProvStatusService statusService;
    @Inject
    public PreProvPairingTransactionService(
            PreProvRequestRepository requestRepository,
            MsisdnInventoryRepository msisdnRepository,
            SimInventoryRepository simRepository,
            PreProvOutboxRepository outboxRepository,
            PreProvKafkaPayloadBuilder payloadBuilder,
            PreProvModuleConfigService configService,
            JsonMapper jsonMapper,
            PreProvStatusService statusService) {

        this.requestRepository = requestRepository;
        this.msisdnRepository = msisdnRepository;
        this.simRepository = simRepository;
        this.outboxRepository = outboxRepository;
        this.payloadBuilder = payloadBuilder;
        this.configService = configService;
        this.jsonMapper = jsonMapper;
        this.statusService = statusService;
    }

    @Transactional
    public void completePairing(String requestId) {

        // 1. Fetch the claimed PreProv request
        PreProvRequest request =
                requestRepository.findById(requestId);

        if (request == null) {
            throw new IllegalStateException(
                    "Pre-provisioning request not found: " + requestId
            );
        }

        // 2. Fetch MSISDN inventory
        MsisdnInventory msisdn = msisdnRepository
                .findByMsisdn(request.msisdn)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "MSISDN inventory not found: " + request.msisdn
                        )
                );

        // 3. Fetch SIM inventory
        SimInventory sim = simRepository
                .findByIccid(request.iccid)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "SIM inventory not found: " + request.iccid
                        )
                );

        // 4. Save previous inventory statuses for rollback
        request.previousMsisdnStatus = msisdn.status;
        request.previousSimStatus = sim.status;

        // 5. Copy inventory details into PreProv request
        request.imsi = sim.imsi;
        request.hlr = sim.hlr;
        request.lineOfBusiness = msisdn.lineOfBusiness;
        request.category = msisdn.category;

        // 6. Update both inventory statuses
        // 20 = local placeholder for Pre-provisioning Pending
        msisdn.status = 20;
        sim.status = 20;

        // Save the MSISDN-SIM pairing relationship
        msisdn.pairedIccid = sim.iccid;
        sim.pairedMsisdn = msisdn.msisdn;

        // 7. Record the transition from VALIDATED to PAIRED.
        String previousStatus = request.status;

        statusService.recordStatusChange(
                request,
                previousStatus,
                "PAIRED",
                "STATE_CHANGE"
        );

        // 8. Build Kafka request payload
        PreProvKafkaRequest payload =
                payloadBuilder.build(request, msisdn, sim);

        try {

            // 9. Convert payload into JSON
            String payloadJson =
                    jsonMapper.writeValueAsString(payload);

            // 10. Prepare Kafka message headers
            String headersJson = jsonMapper.writeValueAsString(
                    Map.of(
                            "correlationId", request.requestId,
                            "eventType", "PRE_PROVISION_REQUEST",
                            "schemaVersion", "1.0",
                            "sourceSystem", "NMS",
                            "eventTime", payload.eventTime().toString()
                    )
            );

            // 11. Create outbox record
            PreProvOutbox outbox = new PreProvOutbox();

            outbox.requestId = request.requestId;
            outbox.topic = configService.getRequestTopic();
            outbox.messageKey = request.msisdn;
            outbox.headers = headersJson;
            outbox.payload = payloadJson;
            outbox.status = "NEW";
            outbox.tryCount = 0;

            // 12. Save outbox record
            outboxRepository.saveOutboxMessage(outbox);

        } catch (JacksonException exception) {

            throw new IllegalStateException(
                    "Failed to serialize pre-provisioning Kafka message",
                    exception
            );
        }
    }
}

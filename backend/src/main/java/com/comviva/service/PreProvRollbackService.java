package com.comviva.service;

import com.comviva.client.InventoryPairingClient;
import com.comviva.dto.InventoryPairingRequest;
import com.comviva.dto.InventoryPairingResponse;
import com.comviva.dto.PreProvKafkaRequest;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.PreProvEvent;
import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.entity.SimInventory;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.PreProvEventRepository;
import com.comviva.repository.PreProvOutboxRepository;
import com.comviva.repository.SimInventoryRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import org.jboss.logging.Logger;

import java.util.Map;

@ApplicationScoped
public class PreProvRollbackService {

    private static final Logger LOG =
            Logger.getLogger(PreProvRollbackService.class);

    private static final int STATUS_PREPROV_FAILED = 22;

    private final InventoryPairingClient pairingClient;
    private final MsisdnInventoryRepository msisdnRepository;
    private final SimInventoryRepository simRepository;
    private final PreProvOutboxRepository outboxRepository;
    private final PreProvEventRepository eventRepository;
    private final PreProvKafkaPayloadBuilder payloadBuilder;
    private final PreProvModuleConfigService configService;
    private final JsonMapper jsonMapper;
    private final PreProvStatusService statusService;
    @Inject
    public PreProvRollbackService(
            InventoryPairingClient pairingClient,
            MsisdnInventoryRepository msisdnRepository,
            SimInventoryRepository simRepository,
            PreProvOutboxRepository outboxRepository,
            PreProvEventRepository eventRepository,
            PreProvKafkaPayloadBuilder payloadBuilder,
            PreProvModuleConfigService configService,
            PreProvStatusService statusService,
            JsonMapper jsonMapper) {

        this.pairingClient = pairingClient;
        this.msisdnRepository = msisdnRepository;
        this.simRepository = simRepository;
        this.outboxRepository = outboxRepository;
        this.eventRepository = eventRepository;
        this.payloadBuilder = payloadBuilder;
        this.configService = configService;
        this.statusService = statusService;
        this.jsonMapper = jsonMapper;
    }

    @Transactional
    public void rollback(PreProvRequest request, String reason) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Pre-provisioning request cannot be null");
        }

        if (request.previousMsisdnStatus == null
                || request.previousSimStatus == null) {
            throw new IllegalStateException(
                    "Previous inventory statuses are missing for request "
                            + request.requestId);
        }

        MsisdnInventory msisdn = msisdnRepository
                .findByMsisdn(request.msisdn)
                .orElseThrow(() -> new IllegalStateException(
                        "MSISDN inventory not found: " + request.msisdn));

        SimInventory sim = simRepository
                .findByIccid(request.iccid)
                .orElseThrow(() -> new IllegalStateException(
                        "SIM inventory not found: " + request.iccid));

        String oldStatus = request.status;

        /*
         * Step 1: If at least one provisioning attempt was published,
         * create a RELEASE message in the outbox.
         */
        int attempts = request.attemptCount == null
                ? 0
                : request.attemptCount;

        if (attempts > 0) {
            createReleaseOutbox(request, msisdn, sim);
        }

        /*
         * Step 2: Call the existing inventory unpair API.
         */
        boolean unpairSuccessful;

        try {
            InventoryPairingResponse response =
                    pairingClient.unpair(
                            new InventoryPairingRequest(
                                    request.msisdn,
                                    request.iccid
                            )
                    );

            unpairSuccessful =
                    response != null && response.success();

            if (!unpairSuccessful) {
                LOG.errorf(
                        "Inventory unpair failed for request %s: %s",
                        request.requestId,
                        response == null
                                ? "No response from unpair API"
                                : response.message()
                );
            }

        } catch (Exception exception) {

            LOG.errorf(
                    exception,
                    "Inventory unpair API threw an exception for request %s",
                    request.requestId
            );

            unpairSuccessful = false;
        }

        /*
         * Step 3A: Unpair successful.
         * Restore the original inventory statuses.
         */
        if (unpairSuccessful) {

            msisdn.status = request.previousMsisdnStatus;
            sim.status = request.previousSimStatus;

            msisdn.pairedIccid = null;
            sim.pairedMsisdn = null;

            request.timeoutAt = null;
            request.nextRetryAt = null;
            request.resultCode = "PPSC002";
            request.resultMessage = "Request rolled back";

            statusService.recordStatusChange(
                    request,
                    oldStatus,
                    "ROLLED_BACK",
                    "STATE_CHANGE"
            );

            LOG.infof(
                    "Rollback completed successfully for request %s",
                    request.requestId
            );

            return;
        }

    
  
    /*
    * Step 3B: Unpair failed.
    * Mark both inventory resources as Pre-provisioning Failed.
    */
    msisdn.status = STATUS_PREPROV_FAILED;
    sim.status = STATUS_PREPROV_FAILED;

    request.timeoutAt = null;
    request.nextRetryAt = null;
    request.resultCode = "PPEC015";
    request.resultMessage =
            "Rollback failed. Manual intervention required.";

    statusService.recordStatusChange(
            request,
            oldStatus,
            "ROLLBACK_FAILED",
            "STATE_CHANGE"
    );

    LOG.errorf(
            "Rollback failed for request %s. Manual intervention required.",
            request.requestId
    );
    }
    private void createReleaseOutbox(
            PreProvRequest request,
            MsisdnInventory msisdn,
            SimInventory sim) {

        PreProvKafkaRequest releasePayload =
                payloadBuilder.buildRelease(request, msisdn, sim);

        try {

            String payloadJson =
                    jsonMapper.writeValueAsString(releasePayload);

            String headersJson = jsonMapper.writeValueAsString(
                    Map.of(
                            "correlationId", request.requestId,
                            "eventType", "PRE_PROVISION_REQUEST",
                            "schemaVersion", "1.0",
                            "sourceSystem", "NMS",
                            "eventTime",
                            releasePayload.eventTime().toString()
                    )
            );

            PreProvOutbox outbox = new PreProvOutbox();

            outbox.requestId = request.requestId;
            outbox.topic = configService.getRequestTopic();
            outbox.messageKey = request.msisdn;
            outbox.headers = headersJson;
            outbox.payload = payloadJson;
            outbox.status = "NEW";
            outbox.tryCount = 0;

            outboxRepository.saveOutboxMessage(outbox);

            LOG.infof(
                    "RELEASE message added to outbox for request %s",
                    request.requestId
            );

        } catch (JacksonException exception) {

            throw new IllegalStateException(
                    "Failed to serialize RELEASE message for request "
                            + request.requestId,
                    exception
            );
        }
    }

    private void saveRollbackEvent(
            PreProvRequest request,
            String fromStatus,
            String toStatus,
            String reason) {

        PreProvEvent event = new PreProvEvent();

        event.requestId = request.requestId;
        event.attempt = request.attemptCount == null
                ? 0
                : request.attemptCount;
        event.eventType = "STATE_CHANGE";
        event.fromStatus = fromStatus;
        event.toStatus = toStatus;
        event.createdBy = "PREPROV_ROLLBACK";

        try {
            event.payload = jsonMapper.writeValueAsString(
                    Map.of(
                            "reason",
                            reason == null ? "Rollback requested" : reason,
                            "resultCode",
                            request.resultCode
                    )
            );
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Failed to serialize rollback audit event",
                    exception
            );
        }

        eventRepository.persist(event);
    }
    @Transactional
    public void enqueueReleaseForLateSuccess(PreProvRequest request) {
 
        if (request == null) {
            throw new IllegalArgumentException("PreProv request is required");
        }

        MsisdnInventory msisdn = msisdnRepository.findById(request.msisdn);
        SimInventory sim = simRepository.findById(request.iccid);

        if (msisdn == null || sim == null) {
            throw new IllegalStateException(
                "Cannot create RELEASE message: MSISDN or SIM inventory not found"
            );
        }

        createReleaseOutbox(request, msisdn, sim);

        LOG.infof(
            "RELEASE message queued for late SUCCESS. requestId=%s",
            request.requestId
        );
    }
}
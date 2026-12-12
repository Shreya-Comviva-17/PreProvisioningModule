
package com.comviva.service;

import com.comviva.dto.PreProvResultMessage;
import com.comviva.entity.PreProvEvent;
import com.comviva.entity.PreProvRequest;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.SimInventory;
import com.comviva.repository.PreProvEventRepository;
import com.comviva.repository.PreProvRequestRepository;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.SimInventoryRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import org.jboss.logging.Logger;

@ApplicationScoped
public class PreProvResultHandler {

    private static final Logger LOG =
            Logger.getLogger(PreProvResultHandler.class);

    private static final int STATUS_PRE_ACTIVATED = 21;

    @Inject
    PreProvEventRepository eventRepository;

    @Inject
    PreProvRequestRepository requestRepository;

    @Inject
    MsisdnInventoryRepository msisdnRepository;

    @Inject
    SimInventoryRepository simRepository;

    @Transactional
    public void handleResult(
            PreProvResultMessage result,
            String rawPayload) {

        if (result == null || result.eventId() == null
                || result.eventId().isBlank()) {
            throw new IllegalArgumentException(
                    "Result message or eventId is missing");
        }

        // 1. Ignore duplicate Kafka events.
        if (eventRepository.existsByKafkaEventId(result.eventId())) {
            LOG.infof("Ignoring duplicate result event: %s",
                    result.eventId());
            return;
        }

        if (result.correlationId() == null
                || result.correlationId().isBlank()) {
            throw new IllegalArgumentException(
                    "Result correlationId is missing");
        }

        if (result.attempt() == null) {
            throw new IllegalArgumentException(
                    "Result attempt is missing");
        }

        // Assumption: correlationId contains our requestId.
        PreProvRequest request = requestRepository
                .findByIdOptional(result.correlationId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "No PreProv request found for correlationId: "
                                + result.correlationId()));

        String oldStatus = request.status;
        String newStatus;

        // 2. Ignore results belonging to older attempts.
        if (result.attempt() < request.attemptCount) {
            saveEvent(result, rawPayload, request,
                    oldStatus, oldStatus);

            LOG.infof("Ignoring older attempt %d for request %s",
                    result.attempt(), request.requestId);
            return;
        }

        // 3. Process the provisioning result.
        String resultStatus = result.status() == null
                ? ""
                : result.status().toUpperCase();

        switch (resultStatus) {

            case "ACCEPTED":
                newStatus = "ACKNOWLEDGED";
                request.status = newStatus;
                break;

            case "SUCCESS":
                newStatus = "SUCCESS";

                MsisdnInventory msisdn = msisdnRepository
                        .findByMsisdn(request.msisdn)
                        .orElseThrow(() -> new IllegalStateException(
                                "MSISDN inventory not found: "
                                        + request.msisdn));

                SimInventory sim = simRepository
                        .findByIccid(request.iccid)
                        .orElseThrow(() -> new IllegalStateException(
                                "SIM inventory not found: "
                                        + request.iccid));

                msisdn.status = STATUS_PRE_ACTIVATED;
                msisdn.barFlag = "Y";

                sim.status = STATUS_PRE_ACTIVATED;
                sim.barFlag = "Y";

                request.status = newStatus;
                break;

            case "FAILED":
            case "PARTIAL":
                newStatus = "FAILED";
                request.status = newStatus;
                break;

            default:
                throw new IllegalArgumentException(
                        "Unsupported provisioning result status: "
                                + result.status());
        }

        // 4. Save result details on the request.
        request.resultCode = result.resultCode();
        request.resultMessage = result.resultMessage();

        // 5. Save the event for audit and duplicate detection.
        saveEvent(result, rawPayload, request,
                oldStatus, newStatus);

        LOG.infof("Processed result %s for request %s. Status: %s",
                result.eventId(), request.requestId, newStatus);
    }

    private void saveEvent(
            PreProvResultMessage result,
            String rawPayload,
            PreProvRequest request,
            String fromStatus,
            String toStatus) {

        PreProvEvent event = new PreProvEvent();

        event.requestId = request.requestId;
        event.attempt = result.attempt();
        event.eventType = result.eventType() != null
                ? result.eventType()
                : "PRE_PROVISION_RESULT";
        event.fromStatus = fromStatus;
        event.toStatus = toStatus;
        event.kafkaEventId = result.eventId();
        event.payload = rawPayload;
        event.createdBy = "KAFKA_CONSUMER";

        eventRepository.persist(event);
    }
}

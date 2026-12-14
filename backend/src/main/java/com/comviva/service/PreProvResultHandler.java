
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
import com.comviva.config.PreProvSettingsService;
import java.time.LocalDateTime;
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

    @Inject
    PreProvSettingsService settingsService;

    @Inject
    PreProvRollbackService rollbackService;

    @Inject
    PreProvStatusService statusService;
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

        

        // Assumption: correlationId contains our requestId.
        
        PreProvRequest request = requestRepository
                .findByIdOptional(result.correlationId())
                .orElseThrow(() -> new UnknownCorrelationIdException(
                        "No PreProv request found for correlationId: "
                                + result.correlationId()
                ));

        
        // Handle results received after the request has been rolled back.
        if ("ROLLED_BACK".equalsIgnoreCase(request.status)) {

        String oldStatus = request.status;

        // Every result received after rollback is recorded as LATE_RESULT.
        saveEvent(
                result,
                rawPayload,
                request,
                oldStatus,
                oldStatus,
                "LATE_RESULT"
        );

        // Only a late SUCCESS requires a RELEASE message and an alert.
        if ("SUCCESS".equalsIgnoreCase(result.status())) {

                rollbackService.enqueueReleaseForLateSuccess(request);

                // Temporary alert log until an actual alert integration is added.
                LOG.errorf(
                "ALERT: Late SUCCESS received after rollback. " +
                "RELEASE message queued. requestId=%s, eventId=%s",
                request.requestId,
                result.eventId()
                );
        }

        // Do not execute normal attempt checks or result processing.
        return;
        }
        if (result.attempt() == null) {
            throw new IllegalArgumentException(
                    "Result attempt is missing");
        }
        String oldStatus = request.status;
        String newStatus;

       int currentAttempt = request.attemptCount == null
        ? 0
        : request.attemptCount;

        // Ignore results belonging to older attempts.
        if (result.attempt() < currentAttempt) {
        saveEvent(result, rawPayload, request, oldStatus, oldStatus);

        LOG.infof("Ignoring older attempt %d for request %s",
                result.attempt(), request.requestId);
        return;
        }

        // Reject results belonging to future attempts.
        if (result.attempt() > currentAttempt) {
        throw new IllegalArgumentException(
                "Result attempt is greater than current request attempt. "
                        + "RequestId=" + request.requestId
        );
        }
        // 3. Process the provisioning result.
        String resultStatus = result.status() == null
                ? ""
                : result.status().toUpperCase();
        boolean rollbackRequired = false;
        switch (resultStatus) {

            case "ACCEPTED":
                newStatus = "ACKNOWLEDGED";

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

      
                request.timeoutAt = null;
                request.nextRetryAt = null;
                break;

        case "FAILED":

                newStatus = "FAILED";

                request.timeoutAt = null;
                request.nextRetryAt = null;


                int maxAttempts = settingsService.getMaxAttempts();

                boolean attemptsRemaining = currentAttempt < maxAttempts;

                if (Boolean.TRUE.equals(result.retryable())
                        && attemptsRemaining) {

                        int delaySeconds =
                                settingsService.getRetryDelaySeconds(currentAttempt);

                        request.nextRetryAt =
                                LocalDateTime.now().plusSeconds(delaySeconds);

                        LOG.infof(
                                "Retry scheduled for request %s. Attempt=%d, NextRetryAt=%s",
                                request.requestId,
                                currentAttempt + 1,
                                request.nextRetryAt
                        );

                } else {

                        LOG.infof(
                                "No retry scheduled for request %s. " +
                                "Retryable=%s, CurrentAttempt=%d, MaxAttempts=%d",
                                request.requestId,
                                result.retryable(),
                                currentAttempt,
                                maxAttempts
                        );

                        rollbackRequired = true;
                }

                break;

        case "PARTIAL":

        newStatus = "FAILED";


        request.timeoutAt = null;
        request.nextRetryAt = null;

        rollbackRequired = true;

        LOG.warnf(
                "PARTIAL result received for request %s. Rollback required.",
                request.requestId
        );

        break;

        default:
        throw new IllegalArgumentException(
                "Unsupported provisioning result status: "
                        + result.status()
        );
        }

        // 4. Save result details on the request.
        request.resultCode = result.resultCode();
        request.resultMessage = result.resultMessage();

        // 5. Record the provisioning result status transition.
        if (oldStatus == null
                || !oldStatus.equalsIgnoreCase(newStatus)) {

        statusService.recordStatusChange(
                request,
                oldStatus,
                newStatus,
                "STATE_CHANGE"
        );
        }

        // Preserve the status produced by the provisioning result.
        // For example, FAILED even if rollback changes it afterward.
        // String resultStatus = newStatus;

        // 6. Trigger rollback when required and enabled.
        if (rollbackRequired
                && settingsService.isRollbackOnFailEnabled()) {

        LOG.infof(
                "Rollback enabled. Initiating rollback for request %s",
                request.requestId
        );

        rollbackService.rollback(
                request,
                "Provisioning result: " + resultStatus
        );

        LOG.infof(
                "Rollback processing completed for request %s. Final status=%s",
                request.requestId,
                request.status
        );
        }

        // 7. Save the incoming Kafka result for audit and duplicate detection.
        // Record the result transition, not the subsequent rollback transition.
        saveEvent(
                result,
                rawPayload,
                request,
                oldStatus,
                resultStatus
        );

        LOG.infof(
                "Processed result %s for request %s. Result status=%s, Final status=%s",
                result.eventId(),
                request.requestId,
                resultStatus,
                request.status
        );
                
        // // 6. Save the event for audit and duplicate detection.
        // saveEvent(result, rawPayload, request,
        //         oldStatus, newStatus);

        // LOG.infof("Processed result %s for request %s. Status: %s",
        //         result.eventId(), request.requestId, newStatus);
    }

    private void saveEvent(
        PreProvResultMessage result,
        String rawPayload,
        PreProvRequest request,
        String fromStatus,
        String toStatus) {

    String eventType = result.eventType() != null
            ? result.eventType()
            : "PRE_PROVISION_RESULT";

    saveEvent(
        result,
        rawPayload,
        request,
        fromStatus,
        toStatus,
        eventType
    );
}

        private void saveEvent(
                PreProvResultMessage result,
                String rawPayload,
                PreProvRequest request,
                String fromStatus,
                String toStatus,
                String eventType) {

        PreProvEvent event = new PreProvEvent();

        event.requestId = request.requestId;
        event.attempt = result.attempt();
        event.eventType = eventType;
        event.fromStatus = fromStatus;
        event.toStatus = toStatus;
        event.kafkaEventId = result.eventId();
        event.payload = rawPayload;
        event.createdBy = "KAFKA_CONSUMER";

        eventRepository.persist(event);
        }
}


package com.comviva.service;

import com.comviva.dto.PreProvStatusMessage;
import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.entity.PreProvEvent;
import com.comviva.repository.PreProvEventRepository;
import com.comviva.repository.PreProvOutboxRepository;
import com.comviva.config.PreProvSettingsService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.persistence.EntityManager;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.Map;

@ApplicationScoped
public class PreProvStatusService {

    @Inject
    PreProvEventRepository eventRepository;

    @Inject
    PreProvOutboxRepository outboxRepository;

    @Inject
    EntityManager entityManager;

    @Inject
    JsonMapper jsonMapper;
    @Inject
PreProvSettingsService settingsService;

    // @ConfigProperty(name = "preprov.status-topic")
    String statusTopic;

    // Existing method: used by PreProvOutboxPublisher.
    @Transactional
    public void recordStatusChange(
            PreProvRequest request,
            String newStatus,
            String eventType) {

        recordStatusChange(
                request,
                request == null ? null : request.status,
                newStatus,
                eventType
        );
    }

    // New overloaded method: allows callers to provide the original status.
    @Transactional
    public void recordStatusChange(
            PreProvRequest request,
            String fromStatus,
            String newStatus,
            String eventType) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Pre-provisioning request cannot be null"
            );
        }

        if (newStatus == null || newStatus.isBlank()) {
            throw new IllegalArgumentException(
                    "New status cannot be empty"
            );
        }

        if (request.msisdn == null || request.msisdn.isBlank()) {
            throw new IllegalStateException(
                    "MSISDN is required to publish status message"
            );
        }

        String previousStatus = fromStatus;
        String eventTime = OffsetDateTime.now().toString();

        // Update request status.
        request.status = newStatus;
        entityManager.merge(request);

        try {

            // Build status message.
            PreProvStatusMessage statusMessage =
                    new PreProvStatusMessage(
                            request.requestId,
                            request.orderId,
                            request.msisdn,
                            request.iccid,
                            newStatus,
                            request.attemptCount,
                            request.resultCode,
                            eventTime
                    );

            String payload =
                    jsonMapper.writeValueAsString(statusMessage);

            // Save state-change event audit record.
            PreProvEvent event = new PreProvEvent();
            event.requestId = request.requestId;
            event.attempt = request.attemptCount;
            event.eventType = eventType;
            event.fromStatus = previousStatus;
            event.toStatus = newStatus;
            event.payload = payload;
            event.createdBy = "SYSTEM";

            eventRepository.persistAndFlush(event);

            // Build Kafka headers.
            Map<String, String> headers = Map.of(
                    "correlationId", request.requestId,
                    "eventType", eventType,
                    "schemaVersion", "1",
                    "sourceSystem", "NMS-PREPROV",
                    "eventTime", eventTime
            );

            // Create status outbox message.
            PreProvOutbox outbox = new PreProvOutbox();
            outbox.requestId = request.requestId;
            outbox.topic = settingsService.getStatusTopic();
            outbox.messageKey = request.msisdn;
            outbox.headers =
                    jsonMapper.writeValueAsString(headers);
            outbox.payload = payload;
            outbox.status = "NEW";
            outbox.tryCount = 0;

            outboxRepository.saveOutboxMessage(outbox);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to record pre-provisioning status change",
                    e
            );
        }
    }
}

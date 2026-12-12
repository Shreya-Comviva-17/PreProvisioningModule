package com.comviva.service;

import com.comviva.config.PreProvSettingsService;
import com.comviva.dto.PreProvKafkaRequest;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.entity.SimInventory;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.PreProvOutboxRepository;
import com.comviva.repository.PreProvRequestRepository;
import com.comviva.repository.SimInventoryRepository;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class PreProvRetryScheduler {

    private static final Logger LOG =
            Logger.getLogger(PreProvRetryScheduler.class);

    private static final int BATCH_SIZE = 10;

    private final PreProvRequestRepository requestRepository;
    private final MsisdnInventoryRepository msisdnRepository;
    private final SimInventoryRepository simRepository;
    private final PreProvOutboxRepository outboxRepository;
    private final PreProvKafkaPayloadBuilder payloadBuilder;
    private final PreProvModuleConfigService configService;
    private final PreProvSettingsService settingsService;
    private final JsonMapper jsonMapper;

    @Inject
    public PreProvRetryScheduler(
            PreProvRequestRepository requestRepository,
            MsisdnInventoryRepository msisdnRepository,
            SimInventoryRepository simRepository,
            PreProvOutboxRepository outboxRepository,
            PreProvKafkaPayloadBuilder payloadBuilder,
            PreProvModuleConfigService configService,
            PreProvSettingsService settingsService,
            JsonMapper jsonMapper) {

        this.requestRepository = requestRepository;
        this.msisdnRepository = msisdnRepository;
        this.simRepository = simRepository;
        this.outboxRepository = outboxRepository;
        this.payloadBuilder = payloadBuilder;
        this.configService = configService;
        this.settingsService = settingsService;
        this.jsonMapper = jsonMapper;
    }

    @Scheduled(
            every = "30s",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP
    )
    @Transactional
    public void scheduleRetries() {

        List<PreProvRequest> requests =
                requestRepository.findDueRetriesForUpdate(BATCH_SIZE);

        for (PreProvRequest request : requests) {

            try {
                scheduleRetry(request);

            } catch (Exception exception) {

                LOG.errorf(
                        exception,
                        "Failed to schedule retry for request %s",
                        request.requestId
                );

                // Keep this transaction's failure visible.
                // Do not silently clear NEXT_RETRY_AT.
                throw exception;
            }
        }
    }

    private void scheduleRetry(PreProvRequest request) {

        int currentAttempt = request.attemptCount == null
                ? 0
                : request.attemptCount;

        int maxAttempts = settingsService.getMaxAttempts();

        if (currentAttempt >= maxAttempts) {

            request.nextRetryAt = null;

            LOG.warnf(
                    "Maximum attempts reached for request %s. " +
                    "CurrentAttempt=%d, MaxAttempts=%d",
                    request.requestId,
                    currentAttempt,
                    maxAttempts
            );

            return;
        }

        // Fetch the inventory records needed to build the retry payload.
        MsisdnInventory msisdn = msisdnRepository
                .findByMsisdn(request.msisdn)
                .orElseThrow(() -> new IllegalStateException(
                        "MSISDN inventory not found: " + request.msisdn
                ));

        SimInventory sim = simRepository
                .findByIccid(request.iccid)
                .orElseThrow(() -> new IllegalStateException(
                        "SIM inventory not found: " + request.iccid
                ));

        // Build the next attempt's Kafka payload.
        PreProvKafkaRequest payload =
                payloadBuilder.build(request, msisdn, sim);

        try {

            String payloadJson =
                    jsonMapper.writeValueAsString(payload);

            String headersJson = jsonMapper.writeValueAsString(
                    Map.of(
                            "correlationId", request.requestId,
                            "eventType", "PRE_PROVISION_REQUEST",
                            "schemaVersion", "1.0",
                            "sourceSystem", "NMS",
                            "eventTime", payload.eventTime().toString()
                    )
            );

            // Create a new outbox message.
            PreProvOutbox outbox = new PreProvOutbox();

            outbox.requestId = request.requestId;
            outbox.topic = configService.getRequestTopic();
            outbox.messageKey = request.msisdn;
            outbox.headers = headersJson;
            outbox.payload = payloadJson;
            outbox.status = "NEW";
            outbox.tryCount = 0;

            outboxRepository.saveOutboxMessage(outbox);

            // Clear the retry time only after the outbox is persisted.
            request.nextRetryAt = null;

            LOG.infof(
                    "Retry scheduled successfully. " +
                    "RequestId=%s, CurrentAttempt=%d, NextAttempt=%d",
                    request.requestId,
                    currentAttempt,
                    currentAttempt + 1
            );

            } catch (RuntimeException exception) {

                LOG.errorf(
                        exception,
                        "Failed to schedule retry for request %s",
                        request.requestId
                );

                throw exception;
            }
    }
}
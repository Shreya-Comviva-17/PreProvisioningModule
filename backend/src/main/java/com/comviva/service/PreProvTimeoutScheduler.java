
package com.comviva.service;

import com.comviva.config.PreProvSettingsService;
import com.comviva.entity.PreProvEvent;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvEventRepository;
import com.comviva.repository.PreProvRequestRepository;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import tools.jackson.databind.json.JsonMapper;

import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class PreProvTimeoutScheduler {

    private static final Logger LOG =
            Logger.getLogger(PreProvTimeoutScheduler.class);

    private static final int BATCH_SIZE = 10;

    private final PreProvRequestRepository requestRepository;
    private final PreProvEventRepository eventRepository;
    private final PreProvSettingsService settingsService;
    private final PreProvRollbackService rollbackService;
    private final JsonMapper jsonMapper;

    @Inject
    public PreProvTimeoutScheduler(
            PreProvRequestRepository requestRepository,
            PreProvEventRepository eventRepository,
            PreProvSettingsService settingsService,
            PreProvRollbackService rollbackService,
            JsonMapper jsonMapper) {

        this.requestRepository = requestRepository;
        this.eventRepository = eventRepository;
        this.settingsService = settingsService;
        this.rollbackService = rollbackService;
        this.jsonMapper = jsonMapper;
    }

    @Scheduled(
            every = "30s",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP
    )
    @Transactional
    public void processTimeouts() {

        List<PreProvRequest> requests =
                requestRepository.findTimedOutRequestsForUpdate(BATCH_SIZE);

        if (requests.isEmpty()) {
            return;
        }

        LOG.infof(
                "Found %d requests with expired provisioning timeouts",
                requests.size()
        );

        for (PreProvRequest request : requests) {
            processTimeout(request);
        }
    }

    private void processTimeout(PreProvRequest request) {

        String previousStatus = request.status;

        int currentAttempt = request.attemptCount == null
                ? 0
                : request.attemptCount;

        int maxAttempts = settingsService.getMaxAttempts();

        LocalDateTime now = LocalDateTime.now();

        // Mark the request as timed out.
        request.status = "TIMEOUT";
        request.timeoutAt = null;
        request.resultMessage =
                "No response received from provisioning system before timeout.";

        // Record the timeout status transition.
        saveTimeoutEvent(request, previousStatus);

        LOG.warnf(
                "Request timed out. RequestId=%s, Attempt=%d, MaxAttempts=%d",
                request.requestId,
                currentAttempt,
                maxAttempts
        );

        // Check whether another attempt is available.
        if (currentAttempt < maxAttempts) {

            int retryDelay =
                    settingsService.getRetryDelaySeconds(currentAttempt);

            request.nextRetryAt = now.plusSeconds(retryDelay);

            LOG.infof(
                    "Retry scheduled after timeout. RequestId=%s, RetryDelay=%d seconds",
                    request.requestId,
                    retryDelay
            );

            return;
        }

        // All attempts have been exhausted.
        request.nextRetryAt = null;

        LOG.warnf(
                "Maximum attempts exhausted for requestId=%s",
                request.requestId
        );

        // Rollback only when enabled in module configuration.
        if (settingsService.isRollbackOnFailEnabled()) {

            LOG.infof(
                    "Rollback enabled. Initiating rollback for requestId=%s",
                    request.requestId
            );

            rollbackService.rollback(
                    request,
                    "Provisioning timeout; maximum attempts exhausted"
            );

        } else {

            LOG.warnf(
                    "Rollback disabled. RequestId=%s remains in TIMEOUT for manual intervention",
                    request.requestId
            );
        }
    }

    private void saveTimeoutEvent(
            PreProvRequest request,
            String previousStatus) {

        try {

            PreProvEvent event = new PreProvEvent();

            event.requestId = request.requestId;
            event.attempt = request.attemptCount;
            event.eventType = "STATE_CHANGE";
            event.fromStatus = previousStatus;
            event.toStatus = "TIMEOUT";
            event.createdBy = "PREPROV_TIMEOUT_SCHEDULER";

            event.payload = jsonMapper.writeValueAsString(
                    Map.of(
                            "reason", "Provisioning response timeout",
                            "requestId", request.requestId,
                            "attempt", request.attemptCount == null
                                    ? 0
                                    : request.attemptCount
                    )
            );

            eventRepository.persist(event);

        } catch (Exception exception) {

            LOG.errorf(
                    exception,
                    "Failed to record timeout event for requestId=%s",
                    request.requestId
            );

            throw new IllegalStateException(
                    "Unable to record timeout event",
                    exception
            );
        }
    }
}

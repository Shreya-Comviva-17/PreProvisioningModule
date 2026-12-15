
package com.comviva.service;

import com.comviva.config.PreProvSettingsService;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvRequestRepository;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.List;

@ApplicationScoped
public class PreProvTimeoutScheduler {

    private static final Logger LOG =
            Logger.getLogger(PreProvTimeoutScheduler.class);

    private static final int BATCH_SIZE = 10;

    private final PreProvRequestRepository requestRepository;
    private final PreProvSettingsService settingsService;
    private final PreProvRollbackService rollbackService;
    private final PreProvStatusService statusService;

    @Inject
    public PreProvTimeoutScheduler(
            PreProvRequestRepository requestRepository,
            PreProvSettingsService settingsService,
            PreProvRollbackService rollbackService,
            PreProvStatusService statusService) {

        this.requestRepository = requestRepository;
        this.settingsService = settingsService;
        this.rollbackService = rollbackService;
        this.statusService = statusService;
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
        // request.status = "TIMEOUT";
        request.timeoutAt = null;
        request.resultMessage =
                "No response received from provisioning system before timeout.";

        // Create TIMEOUT event and status outbox message.
        statusService.recordStatusChange(
                request,
                previousStatus,
                "TIMEOUT",
                "STATE_CHANGE"
        );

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

            // String statusBeforeRollback = request.status;

            rollbackService.rollback(
                    request,
                    "Provisioning timeout; maximum attempts exhausted"
            );

            // if (request.status != null
            //         && !request.status.equalsIgnoreCase(statusBeforeRollback)) {

            //     statusService.recordStatusChange(
            //             request,
            //             statusBeforeRollback,
            //             request.status,
            //             "STATE_CHANGE"
            //     );
            // }

        } else {

            LOG.warnf(
                    "Rollback disabled. RequestId=%s remains in TIMEOUT for manual intervention",
                    request.requestId
            );
        }
    }
}

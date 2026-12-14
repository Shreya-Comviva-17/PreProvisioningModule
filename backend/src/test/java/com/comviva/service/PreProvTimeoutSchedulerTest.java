
package com.comviva.service;

import com.comviva.config.PreProvSettingsService;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvRequestRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PreProvTimeoutSchedulerTest {

    @Mock
    PreProvRequestRepository requestRepository;

    @Mock
    PreProvSettingsService settingsService;

    @Mock
    PreProvRollbackService rollbackService;

    @Mock
    PreProvStatusService statusService;

    private PreProvTimeoutScheduler timeoutScheduler;

    private PreProvRequest request;

    @BeforeEach
    void setUp() {

        timeoutScheduler = new PreProvTimeoutScheduler(
                requestRepository,
                settingsService,
                rollbackService,
                statusService
        );

        request = new PreProvRequest();

        request.requestId = "TEST-REQUEST-001";
        request.msisdn = "628151200431";
        request.iccid = "89620100000004311";
        request.status = "PUBLISHED";
        request.attemptCount = 1;
        request.timeoutAt = LocalDateTime.now().minusMinutes(5);
        request.nextRetryAt = null;
    }

    // Simulates the status update performed by PreProvStatusService.
    private void mockStatusTransition() {

        doAnswer(invocation -> {
            PreProvRequest updatedRequest = invocation.getArgument(0);
            String newStatus = invocation.getArgument(2);

            updatedRequest.status = newStatus;
            return null;

        }).when(statusService).recordStatusChange(
                any(PreProvRequest.class),
                any(),
                anyString(),
                anyString()
        );
    }

    @Test
    void shouldMarkPublishedRequestAsTimeoutAndScheduleRetry() {

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of(request));

        when(settingsService.getMaxAttempts())
                .thenReturn(3);

        when(settingsService.getRetryDelaySeconds(1))
                .thenReturn(60);

        mockStatusTransition();

        timeoutScheduler.processTimeouts();

        assertEquals("TIMEOUT", request.status);
        assertNull(request.timeoutAt);
        assertNotNull(request.nextRetryAt);

        assertTrue(
                request.nextRetryAt.isAfter(
                        LocalDateTime.now().plusSeconds(50)
                )
        );

        assertTrue(
                request.nextRetryAt.isBefore(
                        LocalDateTime.now().plusSeconds(70)
                )
        );

        verify(statusService).recordStatusChange(
                request,
                "PUBLISHED",
                "TIMEOUT",
                "STATE_CHANGE"
        );

        verify(rollbackService, never())
                .rollback(any(), anyString());
    }

    @Test
    void shouldMarkAcknowledgedRequestAsTimeoutAndScheduleRetry() {

        request.status = "ACKNOWLEDGED";

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of(request));

        when(settingsService.getMaxAttempts())
                .thenReturn(3);

        when(settingsService.getRetryDelaySeconds(1))
                .thenReturn(60);

        mockStatusTransition();

        timeoutScheduler.processTimeouts();

        assertEquals("TIMEOUT", request.status);
        assertNull(request.timeoutAt);
        assertNotNull(request.nextRetryAt);

        verify(statusService).recordStatusChange(
                request,
                "ACKNOWLEDGED",
                "TIMEOUT",
                "STATE_CHANGE"
        );

        verify(rollbackService, never())
                .rollback(any(), anyString());
    }

    @Test
    void shouldInvokeRollbackWhenMaximumAttemptsAreExhausted() {

        request.attemptCount = 3;

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of(request));

        when(settingsService.getMaxAttempts())
                .thenReturn(3);

        when(settingsService.isRollbackOnFailEnabled())
                .thenReturn(true);

        mockStatusTransition();

        timeoutScheduler.processTimeouts();

        assertEquals("TIMEOUT", request.status);
        assertNull(request.nextRetryAt);

        verify(rollbackService).rollback(
                request,
                "Provisioning timeout; maximum attempts exhausted"
        );

        verify(statusService).recordStatusChange(
                request,
                "PUBLISHED",
                "TIMEOUT",
                "STATE_CHANGE"
        );
    }

    @Test
    void shouldNotInvokeRollbackWhenRollbackIsDisabled() {

        request.attemptCount = 3;

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of(request));

        when(settingsService.getMaxAttempts())
                .thenReturn(3);

        when(settingsService.isRollbackOnFailEnabled())
                .thenReturn(false);

        mockStatusTransition();

        timeoutScheduler.processTimeouts();

        assertEquals("TIMEOUT", request.status);
        assertNull(request.nextRetryAt);

        verify(rollbackService, never())
                .rollback(any(), anyString());

        verify(statusService).recordStatusChange(
                request,
                "PUBLISHED",
                "TIMEOUT",
                "STATE_CHANGE"
        );
    }

    @Test
    void shouldDoNothingWhenThereAreNoExpiredRequests() {

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of());

        timeoutScheduler.processTimeouts();

        verifyNoInteractions(
                settingsService,
                rollbackService,
                statusService
        );
    }

    @Test
    void shouldDelegateFinalStatusNotificationToRollbackService() {

        request.attemptCount = 3;

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of(request));

        when(settingsService.getMaxAttempts())
                .thenReturn(3);

        when(settingsService.isRollbackOnFailEnabled())
                .thenReturn(true);

        mockStatusTransition();

        doAnswer(invocation -> {
            request.status = "ROLLED_BACK";
            return null;
        }).when(rollbackService).rollback(
                request,
                "Provisioning timeout; maximum attempts exhausted"
        );

        timeoutScheduler.processTimeouts();

        assertEquals("ROLLED_BACK", request.status);

        verify(rollbackService).rollback(
                request,
                "Provisioning timeout; maximum attempts exhausted"
        );

        // Scheduler should publish only the TIMEOUT transition.
        verify(statusService, times(1)).recordStatusChange(
                request,
                "PUBLISHED",
                "TIMEOUT",
                "STATE_CHANGE"
        );
    }
}

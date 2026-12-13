
package com.comviva.service;

import com.comviva.config.PreProvSettingsService;
import com.comviva.entity.PreProvEvent;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvEventRepository;
import com.comviva.repository.PreProvRequestRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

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
    PreProvEventRepository eventRepository;

    @Mock
    PreProvSettingsService settingsService;

    @Mock
    PreProvRollbackService rollbackService;

    private PreProvTimeoutScheduler timeoutScheduler;

    private PreProvRequest request;

    @BeforeEach
    void setUp() {

        timeoutScheduler = new PreProvTimeoutScheduler(
                requestRepository,
                eventRepository,
                settingsService,
                rollbackService,
                JsonMapper.builder().build()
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

    @Test
    void shouldMarkPublishedRequestAsTimeoutAndScheduleRetry() {

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of(request));

        when(settingsService.getMaxAttempts())
                .thenReturn(3);

        when(settingsService.getRetryDelaySeconds(1))
                .thenReturn(60);

        timeoutScheduler.processTimeouts();

        // Verify request status.
        assertEquals("TIMEOUT", request.status);

        // Timeout should be cleared.
        assertNull(request.timeoutAt);

        // Retry should be scheduled after 60 seconds.
        assertNotNull(request.nextRetryAt);

        assertTrue(
                request.nextRetryAt.isAfter(LocalDateTime.now().plusSeconds(50))
        );

        assertTrue(
                request.nextRetryAt.isBefore(LocalDateTime.now().plusSeconds(70))
        );

        // Verify timeout audit event.
        ArgumentCaptor<PreProvEvent> captor =
                ArgumentCaptor.forClass(PreProvEvent.class);

        verify(eventRepository).persist(captor.capture());

        PreProvEvent savedEvent = captor.getValue();

        assertEquals(request.requestId, savedEvent.requestId);
        assertEquals(1, savedEvent.attempt);
        assertEquals("STATE_CHANGE", savedEvent.eventType);
        assertEquals("PUBLISHED", savedEvent.fromStatus);
        assertEquals("TIMEOUT", savedEvent.toStatus);
        assertEquals(
                "PREPROV_TIMEOUT_SCHEDULER",
                savedEvent.createdBy
        );

        verify(rollbackService, never()).rollback(any(), anyString());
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

        timeoutScheduler.processTimeouts();

        assertEquals("TIMEOUT", request.status);
        assertNull(request.timeoutAt);
        assertNotNull(request.nextRetryAt);

        ArgumentCaptor<PreProvEvent> captor =
                ArgumentCaptor.forClass(PreProvEvent.class);

        verify(eventRepository).persist(captor.capture());

        assertEquals("ACKNOWLEDGED", captor.getValue().fromStatus);
        assertEquals("TIMEOUT", captor.getValue().toStatus);

        verify(rollbackService, never()).rollback(any(), anyString());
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

        timeoutScheduler.processTimeouts();

        // Request should first be marked TIMEOUT.
        assertEquals("TIMEOUT", request.status);

        // No further retry should be scheduled.
        assertNull(request.nextRetryAt);

        // Rollback should be invoked.
        verify(rollbackService).rollback(
                request,
                "Provisioning timeout; maximum attempts exhausted"
        );

        // Timeout event should be recorded.
        verify(eventRepository).persist(any(PreProvEvent.class));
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

        timeoutScheduler.processTimeouts();

        // Request remains in TIMEOUT for manual intervention.
        assertEquals("TIMEOUT", request.status);

        assertNull(request.nextRetryAt);

        verify(rollbackService, never()).rollback(any(), anyString());

        verify(eventRepository).persist(any(PreProvEvent.class));
    }

    @Test
    void shouldDoNothingWhenThereAreNoExpiredRequests() {

        when(requestRepository.findTimedOutRequestsForUpdate(10))
                .thenReturn(List.of());

        timeoutScheduler.processTimeouts();

        verifyNoInteractions(
                eventRepository,
                settingsService,
                rollbackService
        );
    }
}

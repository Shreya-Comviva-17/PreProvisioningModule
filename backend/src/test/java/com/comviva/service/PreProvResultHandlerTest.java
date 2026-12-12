
package com.comviva.service;

import com.comviva.config.PreProvSettingsService;
import com.comviva.dto.PreProvResultMessage;
import com.comviva.entity.PreProvEvent;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvEventRepository;
import com.comviva.repository.PreProvRequestRepository;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.SimInventoryRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PreProvResultHandlerTest {

    @Mock
    PreProvEventRepository eventRepository;

    @Mock
    PreProvRequestRepository requestRepository;

    @Mock
    MsisdnInventoryRepository msisdnRepository;

    @Mock
    SimInventoryRepository simRepository;

    @Mock
    PreProvSettingsService settingsService;

    @Mock
    PreProvRollbackService rollbackService;

    private PreProvResultHandler resultHandler;
    private PreProvRequest request;

    @BeforeEach
    void setUp() {

        resultHandler = new PreProvResultHandler();

        resultHandler.eventRepository = eventRepository;
        resultHandler.requestRepository = requestRepository;
        resultHandler.msisdnRepository = msisdnRepository;
        resultHandler.simRepository = simRepository;
        resultHandler.settingsService = settingsService;
        resultHandler.rollbackService = rollbackService;

        request = new PreProvRequest();
        request.requestId = "TEST-REQUEST-001";
        request.status = "PUBLISHED";
        request.attemptCount = 1;

    }

    @Test
    void shouldTriggerRollbackForNonRetryableFailure() {

        when(eventRepository.existsByKafkaEventId("EVENT-001"))
                .thenReturn(false);
        when(requestRepository.findByIdOptional(request.requestId))
                .thenReturn(Optional.of(request));
        when(settingsService.getMaxAttempts()).thenReturn(3);
        when(settingsService.isRollbackOnFailEnabled()).thenReturn(true);

        PreProvResultMessage result = new PreProvResultMessage(
                "EVENT-001",
                "PRE_PROVISION_RESULT",
                request.requestId,
                1,
                "FAILED",
                false,
                "PPEC001",
                "Provisioning failed permanently",
                List.of()
        );

        resultHandler.handleResult(result, "test payload");

        assertEquals("FAILED", request.status);
        assertEquals("PPEC001", request.resultCode);

        verify(rollbackService).rollback(
                request,
                "Provisioning result: FAILED"
        );

        verify(eventRepository).persist(any(PreProvEvent.class));
    }

    @Test
    void shouldScheduleRetryForRetryableFailure() {

        when(eventRepository.existsByKafkaEventId("EVENT-001"))
                .thenReturn(false);
        when(requestRepository.findByIdOptional(request.requestId))
                .thenReturn(Optional.of(request));
        when(settingsService.getMaxAttempts()).thenReturn(3);
        when(settingsService.getRetryDelaySeconds(1)).thenReturn(60);

        PreProvResultMessage result = new PreProvResultMessage(
                "EVENT-001",
                "PRE_PROVISION_RESULT",
                request.requestId,
                1,
                "FAILED",
                true,
                "PPEC002",
                "Temporary provisioning failure",
                List.of()
        );

        resultHandler.handleResult(result, "test payload");

        assertEquals("FAILED", request.status);
        assertNotNull(request.nextRetryAt);

        verify(rollbackService, never())
                .rollback(any(), anyString());

        verify(eventRepository).persist(any(PreProvEvent.class));
    }

    @Test
    void shouldTriggerRollbackForPartialResult() {

        when(eventRepository.existsByKafkaEventId("EVENT-001"))
                .thenReturn(false);
        when(requestRepository.findByIdOptional(request.requestId))
                .thenReturn(Optional.of(request));
        when(settingsService.isRollbackOnFailEnabled()).thenReturn(true);

        PreProvResultMessage result = new PreProvResultMessage(
                "EVENT-001",
                "PRE_PROVISION_RESULT",
                request.requestId,
                1,
                "PARTIAL",
                false,
                "PPEC003",
                "Partial provisioning failure",
                List.of()
        );

        resultHandler.handleResult(result, "test payload");

        assertEquals("FAILED", request.status);

        verify(rollbackService).rollback(
                request,
                "Provisioning result: PARTIAL"
        );

        verify(eventRepository).persist(any(PreProvEvent.class));
    }

    @Test
    void shouldNotRollbackWhenRollbackSettingIsDisabled() {

        when(eventRepository.existsByKafkaEventId("EVENT-001"))
                .thenReturn(false);
        when(requestRepository.findByIdOptional(request.requestId))
                .thenReturn(Optional.of(request));
        when(settingsService.getMaxAttempts()).thenReturn(3);
        when(settingsService.isRollbackOnFailEnabled()).thenReturn(false);

        PreProvResultMessage result = new PreProvResultMessage(
                "EVENT-001",
                "PRE_PROVISION_RESULT",
                request.requestId,
                1,
                "FAILED",
                false,
                "PPEC001",
                "Provisioning failed permanently",
                List.of()
        );

        resultHandler.handleResult(result, "test payload");

        assertEquals("FAILED", request.status);

        verify(rollbackService, never())
                .rollback(any(), anyString());

        verify(eventRepository).persist(any(PreProvEvent.class));
    }
    @Test
    void shouldIgnoreDuplicateResultEvent() {

        when(eventRepository.existsByKafkaEventId("EVENT-001"))
                .thenReturn(true);

        PreProvResultMessage result = new PreProvResultMessage(
                "EVENT-001",
                "PRE_PROVISION_RESULT",
                request.requestId,
                1,
                "FAILED",
                false,
                "PPEC001",
                "Duplicate result",
                List.of()
        );

        resultHandler.handleResult(result, "test payload");

        assertEquals("PUBLISHED", request.status);

        verify(requestRepository, never())
                .findByIdOptional(anyString());

        verify(eventRepository, never()).persist(any(PreProvEvent.class));
        verifyNoInteractions(rollbackService);
    }
    @Test
    void shouldIgnoreOlderAttemptResult() {

        when(eventRepository.existsByKafkaEventId("EVENT-001"))
                .thenReturn(false);
        when(requestRepository.findByIdOptional(request.requestId))
                .thenReturn(Optional.of(request));
        request.attemptCount = 2;

        PreProvResultMessage result = new PreProvResultMessage(
                "EVENT-001",
                "PRE_PROVISION_RESULT",
                request.requestId,
                1,
                "FAILED",
                false,
                "PPEC001",
                "Old attempt result",
                List.of()
        );

        resultHandler.handleResult(result, "test payload");

        assertEquals("PUBLISHED", request.status);

        verify(eventRepository).persist(any(PreProvEvent.class));
        verifyNoInteractions(rollbackService);
    }
}

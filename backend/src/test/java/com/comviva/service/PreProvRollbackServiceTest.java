
package com.comviva.service;

import com.comviva.client.InventoryPairingClient;
import com.comviva.dto.InventoryPairingResponse;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.entity.SimInventory;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.PreProvEventRepository;
import com.comviva.repository.PreProvOutboxRepository;
import com.comviva.repository.SimInventoryRepository;
import com.comviva.dto.PreProvKafkaRequest;


import java.time.OffsetDateTime;

import org.mockito.ArgumentCaptor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PreProvRollbackServiceTest {

    @Mock
    InventoryPairingClient pairingClient;

    @Mock
    MsisdnInventoryRepository msisdnRepository;

    @Mock
    SimInventoryRepository simRepository;

    @Mock
    PreProvOutboxRepository outboxRepository;

    @Mock
    PreProvEventRepository eventRepository;

    @Mock
    PreProvKafkaPayloadBuilder payloadBuilder;

    @Mock
    PreProvModuleConfigService configService;
    
    @Mock
    PreProvStatusService statusService;
    private PreProvRollbackService rollbackService;

    private PreProvRequest request;
    private MsisdnInventory msisdn;
    private SimInventory sim;

    @BeforeEach
    void setUp() {

        rollbackService = new PreProvRollbackService(
                pairingClient,
                msisdnRepository,
                simRepository,
                outboxRepository,
                eventRepository,
                payloadBuilder,
                configService,
                statusService,
                JsonMapper.builder().build()
        );

        request = new PreProvRequest();
        request.requestId = "TEST-REQUEST-001";
        request.msisdn = "628151200431";
        request.iccid = "89620100000004311";
        request.status = "FAILED";
        request.attemptCount = 0;
        request.previousMsisdnStatus = 2;
        request.previousSimStatus = 2;
        request.resultCode = "PPEC001";

        doAnswer(invocation -> {
            request.status = invocation.getArgument(2);
            return null;
        }).when(statusService).recordStatusChange(
                any(PreProvRequest.class),
                any(),
                any(),
                any()
        );

        msisdn = new MsisdnInventory();
        msisdn.msisdn = request.msisdn;
        msisdn.status = 20;
        msisdn.pairedIccid = request.iccid;

        sim = new SimInventory();
        sim.iccid = request.iccid;
        sim.status = 20;
        sim.pairedMsisdn = request.msisdn;

        when(msisdnRepository.findByMsisdn(request.msisdn))
                .thenReturn(Optional.of(msisdn));

        when(simRepository.findByIccid(request.iccid))
                .thenReturn(Optional.of(sim));
    }

    @Test
    void shouldRestoreInventoryWhenRollbackSucceeds() {

        when(pairingClient.unpair(any()))
                .thenReturn(new InventoryPairingResponse(
                        true,
                        "Unpair successful"
                ));

        rollbackService.rollback(request, "Testing successful rollback");

        // Request should be rolled back.
        assertEquals("ROLLED_BACK", request.status);

        // Previous inventory statuses should be restored.
        assertEquals(2, msisdn.status);
        assertEquals(2, sim.status);

        // Inventory pairing should be cleared.
        assertNull(msisdn.pairedIccid);
        assertNull(sim.pairedMsisdn);

        // Retry and timeout values should be cleared.
        assertNull(request.timeoutAt);
        assertNull(request.nextRetryAt);

        assertEquals("PPSC002", request.resultCode);

        verify(pairingClient).unpair(any());
        verify(statusService).recordStatusChange(
                request,
                "FAILED",
                "ROLLED_BACK",
                "STATE_CHANGE"
        );
    }

    @Test
    void shouldMarkRollbackFailedWhenUnpairFails() {

        when(pairingClient.unpair(any()))
                .thenReturn(new InventoryPairingResponse(
                        false,
                        "Unpair operation rejected"
                ));

        rollbackService.rollback(request, "Testing failed rollback");

        // Request should indicate rollback failure.
        assertEquals("ROLLBACK_FAILED", request.status);

        // Both inventory statuses should become 22.
        assertEquals(22, msisdn.status);
        assertEquals(22, sim.status);

        assertEquals("PPEC015", request.resultCode);

        verify(pairingClient).unpair(any());
        verify(statusService).recordStatusChange(
                request,
                "FAILED",
                "ROLLBACK_FAILED",
                "STATE_CHANGE"
        );
    }
    @Test
    void shouldCreateReleaseOutboxWhenRollbackHasPublishedAttempt() {

        request.attemptCount = 1;
        request.orderId = "ORDER-001";
        request.productionType = "PAIR_PREACT";
        request.channel = "PORTAL";

        PreProvKafkaRequest releasePayload =
                new PreProvKafkaRequest(
                        "EVENT-001",
                        "PRE_PROVISION_REQUEST",
                        "1.0",
                        OffsetDateTime.now(),
                        request.requestId,
                        1,
                        "RELEASE",
                        request.orderId,
                        request.productionType,
                        request.channel,
                        new PreProvKafkaRequest.Subscriber(
                                msisdn.msisdn,
                                msisdn.lineOfBusiness,
                                msisdn.category
                        ),
                        new PreProvKafkaRequest.Sim(
                                sim.iccid,
                                sim.imsi,
                                sim.hlr
                        ),
                        new PreProvKafkaRequest.Profile(
                                request.planCode
                        ),
                        "nms.preprov.result.v1"
                );

        when(payloadBuilder.buildRelease(request, msisdn, sim))
                .thenReturn(releasePayload);

        when(configService.getRequestTopic())
                .thenReturn("nms.preprov.request.v1");

        when(pairingClient.unpair(any()))
                .thenReturn(new InventoryPairingResponse(
                        true,
                        "Unpair successful"
                ));

        rollbackService.rollback(
                request,
                "Testing rollback after published attempt"
        );

        // Verify rollback.
        assertEquals("ROLLED_BACK", request.status);
        assertEquals(2, msisdn.status);
        assertEquals(2, sim.status);

        // Verify RELEASE outbox creation.
        ArgumentCaptor<PreProvOutbox> captor =
                ArgumentCaptor.forClass(PreProvOutbox.class);

        verify(outboxRepository).saveOutboxMessage(captor.capture());

        PreProvOutbox savedOutbox = captor.getValue();

        assertEquals(request.requestId, savedOutbox.requestId);
        assertEquals("nms.preprov.request.v1", savedOutbox.topic);
        assertEquals("NEW", savedOutbox.status);

        assertTrue(savedOutbox.payload.contains("\"RELEASE\""));

        verify(pairingClient).unpair(any());
    }
}

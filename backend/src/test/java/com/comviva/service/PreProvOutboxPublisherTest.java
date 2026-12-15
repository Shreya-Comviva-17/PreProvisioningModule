
package com.comviva.service;

import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvOutboxRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PreProvOutboxPublisherTest {

    @Mock
    PreProvOutboxRepository outboxRepository;

    @Mock
    PreProvKafkaProducer kafkaProducer;

    @Mock
    EntityManager entityManager;

    @Mock
    PreProvStatusProducer statusProducer;

    @Mock
    PreProvStatusService statusService;

    private PreProvOutboxPublisher publisher;

    private PreProvOutbox outbox;
    private PreProvRequest request;

   
    @BeforeEach
    void setUp() {

        publisher = new PreProvOutboxPublisher();

        publisher.outboxRepository = outboxRepository;
        publisher.kafkaProducer = kafkaProducer;
        publisher.statusProducer = statusProducer;
        publisher.statusService = statusService;
        publisher.entityManager = entityManager;
        publisher.jsonMapper = JsonMapper.builder().build();

        publisher.timeoutSeconds = 300;

        // Manually inject configuration properties for unit testing.
        publisher.requestTopic = "nms.preprov.request.v1";
        publisher.statusTopic = "nms.preprov.status.v1";

        request = new PreProvRequest();
        request.requestId = "TEST-REQUEST-001";
        request.status = "ROLLED_BACK";
        request.attemptCount = 1;

        outbox = new PreProvOutbox();
        outbox.outboxId = 1L;
        outbox.requestId = request.requestId;
        outbox.topic = "nms.preprov.request.v1";
        outbox.messageKey = "628151200431";
        outbox.status = "NEW";
        outbox.tryCount = 0;
    }


    @Test
    void shouldPublishReleaseWithoutChangingRequestStatus() {

        outbox.payload = """
            {
                "eventId": "EVENT-001",
                "eventType": "PRE_PROVISION_REQUEST",
                "schemaVersion": "1.0",
                "correlationId": "TEST-REQUEST-001",
                "attempt": 1,
                "action": "RELEASE"
            }
            """;

        when(outboxRepository.findNewForUpdate(10))
                .thenReturn(List.of(outbox));

        when(entityManager.find(
                PreProvRequest.class,
                request.requestId
        )).thenReturn(request);

        when(kafkaProducer.publish(outbox))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishPendingMessages();

        // Outbox should be marked as SENT.
        assertEquals("SENT", outbox.status);
        assertNotNull(outbox.sentAt);

        // Request should remain unchanged.
        assertEquals("ROLLED_BACK", request.status);
        assertEquals(1, request.attemptCount);
        assertNull(request.timeoutAt);

        verify(kafkaProducer).publish(outbox);
    }

    @Test
    void shouldUpdateRequestWhenPreactivateIsPublished() {

        outbox.payload = """
            {
                "eventId": "EVENT-002",
                "eventType": "PRE_PROVISION_REQUEST",
                "schemaVersion": "1.0",
                "correlationId": "TEST-REQUEST-001",
                "attempt": 2,
                "action": "PREACTIVATE"
            }
            """;

        request.status = "PAIRED";
        request.attemptCount = 1;

        when(outboxRepository.findNewForUpdate(10))
                .thenReturn(List.of(outbox));

        when(entityManager.find(
                PreProvRequest.class,
                request.requestId
        )).thenReturn(request);

        when(kafkaProducer.publish(outbox))
                .thenReturn(CompletableFuture.completedFuture(null));
        doAnswer(invocation -> {
            PreProvRequest request = invocation.getArgument(0);
            String newStatus = invocation.getArgument(2);
            request.status = newStatus;
            return null;
        }).when(statusService).recordStatusChange(
                any(PreProvRequest.class),
                anyString(),
                anyString(),
                anyString()
        );
        LocalDateTime beforePublishing = LocalDateTime.now();

        publisher.publishPendingMessages();
        
        LocalDateTime afterPublishing = LocalDateTime.now();

        // Outbox should be marked as SENT.
        assertEquals("SENT", outbox.status);

        // Request should be updated.
        assertEquals("PUBLISHED", request.status);
        assertEquals(2, request.attemptCount);

        assertNotNull(request.timeoutAt);

        assertFalse(request.timeoutAt.isBefore(
                beforePublishing.plusSeconds(300)
        ));

        assertFalse(request.timeoutAt.isAfter(
                afterPublishing.plusSeconds(300)
        ));

        verify(kafkaProducer).publish(outbox);
    }
}

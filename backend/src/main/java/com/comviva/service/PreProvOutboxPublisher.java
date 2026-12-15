
package com.comviva.service;

import com.comviva.dto.PreProvKafkaRequest;
import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvOutboxRepository;

import io.quarkus.scheduler.Scheduled;
import tools.jackson.databind.json.JsonMapper;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@ApplicationScoped
public class PreProvOutboxPublisher {

    private static final Logger LOG =
            Logger.getLogger(PreProvOutboxPublisher.class);

    @Inject
    PreProvOutboxRepository outboxRepository;

    @Inject
    PreProvKafkaProducer kafkaProducer;

    @Inject
    PreProvStatusProducer statusProducer;

    @Inject
    PreProvStatusService statusService;

    @Inject
    EntityManager entityManager;

    @Inject
    JsonMapper jsonMapper;

    @ConfigProperty(
        name = "preprov.timeout-sec",
        defaultValue = "300"
    )
    int timeoutSeconds;

    @ConfigProperty(
        name = "mp.messaging.outgoing.preprov-requests.topic"
    )
    String requestTopic;

    @ConfigProperty(
        name = "preprov.status-topic"
    )
    String statusTopic;

    @Scheduled(
        every = "1s",
        concurrentExecution = Scheduled.ConcurrentExecution.SKIP
    )
    @Transactional
    public void publishPendingMessages() {

        List<PreProvOutbox> messages =
                outboxRepository.findNewForUpdate(10);

        for (PreProvOutbox outbox : messages) {

            try {

                if (requestTopic.equals(outbox.topic)) {

                    publishRequestMessage(outbox);

                } else if (statusTopic.equals(outbox.topic)) {

                    publishStatusMessage(outbox);

                } else {

                    throw new IllegalArgumentException(
                            "Unsupported outbox topic: " + outbox.topic
                    );
                }

                // Mark outbox record as SENT after Kafka acknowledgement.
                outbox.status = "SENT";
                outbox.sentAt = LocalDateTime.now();

                LOG.infof(
                        "Outbox message published successfully. " +
                        "OutboxId=%d, RequestId=%s, Topic=%s",
                        outbox.outboxId,
                        outbox.requestId,
                        outbox.topic
                );

            } catch (Exception e) {

                outbox.tryCount =
                        (outbox.tryCount == null
                                ? 0
                                : outbox.tryCount) + 1;

                LOG.errorf(
                        e,
                        "Kafka publishing failed. " +
                        "OutboxId=%d, RequestId=%s, Topic=%s, TryCount=%d",
                        outbox.outboxId,
                        outbox.requestId,
                        outbox.topic,
                        outbox.tryCount
                );
            }
        }
    }

    private void publishRequestMessage(PreProvOutbox outbox)
            throws Exception {

        PreProvKafkaRequest kafkaRequest =
                jsonMapper.readValue(
                        outbox.payload,
                        PreProvKafkaRequest.class
                );

        String action = kafkaRequest.action();

        if (action == null
                || (!action.equalsIgnoreCase("PREACTIVATE")
                && !action.equalsIgnoreCase("RELEASE"))) {

            throw new IllegalArgumentException(
                    "Unsupported Kafka action: " + action
            );
        }

        PreProvRequest request =
                entityManager.find(
                        PreProvRequest.class,
                        outbox.requestId
                );

        if (request == null) {
            throw new IllegalStateException(
                    "Request not found: " + outbox.requestId
            );
        }

        kafkaProducer.publish(outbox)
                .toCompletableFuture()
                .get(10, TimeUnit.SECONDS);

        if ("PREACTIVATE".equalsIgnoreCase(action)) {

            request.attemptCount =
                    (request.attemptCount == null
                            ? 0
                            : request.attemptCount) + 1;

            request.timeoutAt =
                    LocalDateTime.now()
                            .plusSeconds(timeoutSeconds);

            // Record PUBLISHED status, audit event and status outbox.
            String previousStatus = request.status;

                statusService.recordStatusChange(
                        request,
                        previousStatus,
                        "PUBLISHED",
                        "STATE_CHANGE"
                );

            LOG.infof(
                    "PREACTIVATE message published. " +
                    "OutboxId=%d, RequestId=%s, Attempt=%d",
                    outbox.outboxId,
                    outbox.requestId,
                    request.attemptCount
            );

        } else {

            // RELEASE must not change provisioning request state.
            LOG.infof(
                    "RELEASE message published. " +
                    "OutboxId=%d, RequestId=%s. " +
                    "Request status and attempt count unchanged.",
                    outbox.outboxId,
                    outbox.requestId
            );
        }
    }

    private void publishStatusMessage(PreProvOutbox outbox)
            throws Exception {

        statusProducer.publish(
                outbox.messageKey,
                outbox.payload,
                outbox.headers
        ).toCompletableFuture().get(10, TimeUnit.SECONDS);

        LOG.infof(
                "Status message published. " +
                "OutboxId=%d, RequestId=%s, MSISDN=%s",
                outbox.outboxId,
                outbox.requestId,
                outbox.messageKey
        );
    }
}

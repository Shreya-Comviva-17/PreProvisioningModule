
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
    EntityManager entityManager;

    @Inject
    JsonMapper jsonMapper;

    @ConfigProperty(
        name = "preprov.timeout-sec",
        defaultValue = "300"
    )
    int timeoutSeconds;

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

                // Read the Kafka payload to identify the action.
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

                // Find the corresponding request.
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

                // Publish message and wait for Kafka acknowledgement.
                kafkaProducer.publish(outbox)
                        .toCompletableFuture()
                        .get(10, TimeUnit.SECONDS);

                // Mark outbox record as SENT.
                outbox.status = "SENT";
                outbox.sentAt = LocalDateTime.now();

                // Update request only for PREACTIVATE.
                if ("PREACTIVATE".equalsIgnoreCase(action)) {

                    request.status = "PUBLISHED";

                    request.attemptCount =
                            (request.attemptCount == null
                                    ? 0
                                    : request.attemptCount) + 1;

                    request.timeoutAt =
                            LocalDateTime.now()
                                    .plusSeconds(timeoutSeconds);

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

            } catch (Exception e) {

                outbox.tryCount =
                        (outbox.tryCount == null
                                ? 0
                                : outbox.tryCount) + 1;

                LOG.errorf(
                        e,
                        "Kafka publishing failed. " +
                        "OutboxId=%d, RequestId=%s, TryCount=%d",
                        outbox.outboxId,
                        outbox.requestId,
                        outbox.tryCount
                );
            }
        }
    }
}

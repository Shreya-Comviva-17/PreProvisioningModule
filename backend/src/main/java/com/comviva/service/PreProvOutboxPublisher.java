
package com.comviva.service;

import com.comviva.entity.PreProvOutbox;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvOutboxRepository;

import io.quarkus.scheduler.Scheduled;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.jboss.logging.Logger;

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

    @ConfigProperty(
        name = "preprov.timeout-sec",
        defaultValue = "300"
    )
    int timeoutSeconds;

    @Scheduled(every = "1s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    public void publishPendingMessages() {

        List<PreProvOutbox> messages =
                outboxRepository.findNewForUpdate(10);

        for (PreProvOutbox outbox : messages) {

            try {

                // Publish message and wait for Kafka acknowledgement
                kafkaProducer.publish(outbox)
                        .toCompletableFuture()
                        .get(10, TimeUnit.SECONDS);

                // Update outbox record
                outbox.status = "SENT";
                outbox.sentAt = LocalDateTime.now();

                // Update corresponding request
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

                request.status = "PUBLISHED";

                request.attemptCount =
                        (request.attemptCount == null
                                ? 0
                                : request.attemptCount) + 1;

                request.timeoutAt =
                        LocalDateTime.now()
                                .plusSeconds(timeoutSeconds);

                LOG.infof(
                        "Kafka message published successfully. " +
                        "OutboxId=%d, RequestId=%s",
                        outbox.outboxId,
                        outbox.requestId
                );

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

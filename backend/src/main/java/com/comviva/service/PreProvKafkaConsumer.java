
package com.comviva.service;

import com.comviva.dto.PreProvResultMessage;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.jboss.logging.Logger;

import tools.jackson.databind.json.JsonMapper;

@ApplicationScoped
public class PreProvKafkaConsumer {

    private static final Logger LOG =
            Logger.getLogger(PreProvKafkaConsumer.class);

    @Inject
    JsonMapper jsonMapper;

    @Inject
    PreProvResultHandler resultHandler;

    @Incoming("preprov-results")
    @Retry(
        maxRetries = 2,
        abortOn = UnknownCorrelationIdException.class
    )
    public void consume(String payload) {
            // Temporary log to count retry attempts
        //    LOG.warnf("DLQ RETRY TEST - Consumer invoked. Payload: %s", payload);
        try {

            LOG.infof("Received Kafka result: %s", payload);

            PreProvResultMessage result =
                    jsonMapper.readValue(
                            payload,
                            PreProvResultMessage.class
                    );

            resultHandler.handleResult(result, payload);

        } catch (UnknownCorrelationIdException e) {

            LOG.error(
                    "Unknown correlation ID. Sending message to DLQ.",
                    e
            );

            throw e;

        } catch (Exception e) {

            LOG.error(
                    "Failed to process PreProv result. Retrying.",
                    e
            );

            throw new RuntimeException(
                    "Failed to process Kafka result",
                    e
            );
        }
    }
}

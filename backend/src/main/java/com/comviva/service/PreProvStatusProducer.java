
package com.comviva.service;

import com.comviva.config.PreProvSettingsService;
import com.comviva.dto.PreProvStatusMessage;

import org.apache.kafka.common.header.Headers;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.apache.kafka.common.header.internals.RecordHeaders;
import org.eclipse.microprofile.reactive.messaging.Channel;

import org.eclipse.microprofile.reactive.messaging.Message;
import io.smallrye.reactive.messaging.kafka.api.OutgoingKafkaRecordMetadata;
import tools.jackson.core.type.TypeReference;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletionStage;

import tools.jackson.databind.json.JsonMapper;

@ApplicationScoped
public class PreProvStatusProducer {

    @Inject
    @Channel("preprov-status")
    MutinyEmitter<String> emitter;

    @Inject
    JsonMapper jsonMapper;

    @Inject
    PreProvSettingsService settingsService;

    public CompletionStage<Void> publish(PreProvStatusMessage message) {

        try {
            String payload = jsonMapper.writeValueAsString(message);

            String headersJson = jsonMapper.writeValueAsString(
                    Map.of(
                            "correlationId", message.correlationId(),
                            "eventType", "STATE_CHANGE",
                            "schemaVersion", "1",
                            "sourceSystem", "NMS-PREPROV",
                            "eventTime", message.eventTime()
                    )
            );

            return publish(message.msisdn(), payload, headersJson);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to serialize pre-provisioning status message",
                    e
            );
        }
    }

    // Publish an already serialized status payload from the outbox.
    public CompletionStage<Void> publish(
        String messageKey,
        String payload,
        String headersJson) {

        try {
            Map<String, String> headers =
                    jsonMapper.readValue(
                            headersJson,
                            new TypeReference<Map<String, String>>() {}
                    );

            // Build Kafka headers.
            Headers kafkaHeaders = new RecordHeaders();

            headers.forEach((name, value) ->
                    kafkaHeaders.add(
                            name,
                            value.getBytes(StandardCharsets.UTF_8)
                    )
            );

            // Attach topic, key and headers.
            OutgoingKafkaRecordMetadata<String> metadata =
                    OutgoingKafkaRecordMetadata.<String>builder()
                            .withTopic(settingsService.getStatusTopic())
                            .withKey(messageKey)
                            .withHeaders(kafkaHeaders)
                            .build();

            Message<String> kafkaMessage =
                    Message.of(payload).addMetadata(metadata);

            return emitter.sendMessage(kafkaMessage)
                    .subscribeAsCompletionStage();

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to publish pre-provisioning status message",
                    e
            );
        }
    }
}

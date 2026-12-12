
package com.comviva.service;

import com.comviva.entity.PreProvOutbox;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;

import io.smallrye.reactive.messaging.kafka.Record;

import java.util.concurrent.CompletionStage;

@ApplicationScoped
public class PreProvKafkaProducer {

    @Inject
    @Channel("preprov-requests")
    Emitter<Record<String, String>> emitter;

    public CompletionStage<Void> publish(PreProvOutbox outbox) {

        Record<String, String> record =
                Record.of(outbox.messageKey, outbox.payload);

        return emitter.send(record);
    }
}

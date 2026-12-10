package com.comviva.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PreProvKafkaRequest(
        String eventId,
        String eventType,
        String schemaVersion,
        OffsetDateTime eventTime,
        String correlationId,
        int attempt,
        String action,
        String orderId,
        String productionType,
        String channel,
        Subscriber subscriber,
        Sim sim,
        Profile profile,
        String replyTo
) {

    public record Subscriber(
            String msisdn,
            String lineOfBusiness,
            String category
    ) {}

    public record Sim(
            String iccid,
            String imsi,
            String hlr
    ) {}

    public record Profile(
            String planCode
    ) {}
}
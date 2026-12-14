package com.comviva.service;

import com.comviva.dto.PreProvKafkaRequest;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.PreProvRequest;
import com.comviva.entity.SimInventory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.OffsetDateTime;
import java.util.UUID;

@ApplicationScoped
public class PreProvKafkaPayloadBuilder {

    private final PreProvModuleConfigService configService;

    @Inject
    public PreProvKafkaPayloadBuilder(
            PreProvModuleConfigService configService) {
        this.configService = configService;
    }

    public PreProvKafkaRequest build(
            PreProvRequest request,
            MsisdnInventory msisdn,
            SimInventory sim) {

        return new PreProvKafkaRequest(
                UUID.randomUUID().toString(),
                "PRE_PROVISION_REQUEST",
                "1.0",
                OffsetDateTime.now(),
                request.requestId,
                (request.attemptCount == null ? 0 : request.attemptCount) + 1,
                "PREACTIVATE",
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

                configService.getResultTopic()
        );
    }
    public PreProvKafkaRequest buildRelease(
        PreProvRequest request,
        MsisdnInventory msisdn,
        SimInventory sim) {

        return new PreProvKafkaRequest(
                UUID.randomUUID().toString(),
                "PRE_PROVISION_REQUEST",
                "1.0",
                OffsetDateTime.now(),
                request.requestId,
                request.attemptCount == null ? 0 : request.attemptCount,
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

                configService.getResultTopic()
        );
    }
}
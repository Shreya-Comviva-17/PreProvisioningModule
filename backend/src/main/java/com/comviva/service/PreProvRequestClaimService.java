
package com.comviva.service;

import com.comviva.dto.PreProvValidationRequest;
import com.comviva.entity.PreProvRequest;
import com.comviva.repository.PreProvRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class PreProvRequestClaimService {

    private final PreProvRequestRepository repository;
    private final PreProvRequestIdGenerator idGenerator;

    @Inject
    public PreProvRequestClaimService(
            PreProvRequestRepository repository,
            PreProvRequestIdGenerator idGenerator) {
        this.repository = repository;
        this.idGenerator = idGenerator;
    }

    @Transactional
    public PreProvRequest claimValidatedRequest(
            PreProvValidationRequest request,
            String dealerId) {

        PreProvRequest entity = buildRequest(request, dealerId);

        entity.requestId = idGenerator.generateRequestId();
        entity.status = "VALIDATED";

        repository.claimRequest(entity);

        return entity;
    }

    @Transactional
    public PreProvRequest saveRejectedRequest(
            PreProvValidationRequest request,
            String dealerId) {

        PreProvRequest entity = buildRequest(request, dealerId);

        entity.requestId = idGenerator.generateRequestId();
        entity.status = "REJECTED";

        repository.claimRequest(entity);

        return entity;
    }

    private PreProvRequest buildRequest(
            PreProvValidationRequest request,
            String dealerId) {

        PreProvRequest entity = new PreProvRequest();

        entity.orderId = request.orderId();
        entity.productionType = request.productionType();
        entity.msisdn = request.msisdn();
        entity.iccid = request.iccid();
        entity.planCode = request.planCode();
        entity.channel = request.channel();
        entity.remarks = request.remarks();

        entity.createdBy = dealerId;
        entity.attemptCount = 0;
        entity.barFlag = "N";

        return entity;
    }
}

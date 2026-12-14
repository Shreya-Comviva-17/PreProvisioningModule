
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
    private final PreProvStatusService statusService;
    @Inject
    public PreProvRequestClaimService(
            PreProvRequestRepository repository,
            PreProvRequestIdGenerator idGenerator,
         PreProvStatusService statusService) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.statusService = statusService;
    }

    @Transactional
    public PreProvRequest claimValidatedRequest(
            PreProvValidationRequest request,
            String dealerId) {

        PreProvRequest entity = buildRequest(request, dealerId);

        entity.requestId = idGenerator.generateRequestId();
        entity.status = "VALIDATED";

        repository.claimRequest(entity);
        statusService.recordStatusChange(
        entity,
        null,
        "VALIDATED",
        "STATE_CHANGE"
        );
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
        statusService.recordStatusChange(
            entity,
            null,
            "REJECTED",
            "STATE_CHANGE"
        );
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
    @Transactional
    public void markRequestRejected(
            String requestId,
            String resultCode,
            String resultMessage) {

        PreProvRequest entity = repository.findById(requestId);

        if (entity == null) {
            throw new IllegalStateException(
                    "Pre-provisioning request not found: " + requestId
            );
        }

        String previousStatus = entity.status;

        entity.resultCode = resultCode;
        entity.resultMessage = resultMessage;

        statusService.recordStatusChange(
                entity,
                previousStatus,
                "REJECTED",
                "STATE_CHANGE"
        );
        
     
    }
    @Transactional
    public void markRollbackFailed(
            String requestId,
            String resultCode,
            String resultMessage) {

        PreProvRequest entity = repository.findById(requestId);

        if (entity == null) {
            throw new IllegalStateException(
                    "Pre-provisioning request not found: " + requestId
            );
        }

        String previousStatus = entity.status;

        entity.resultCode = resultCode;
        entity.resultMessage = resultMessage;

        statusService.recordStatusChange(
                entity,
                previousStatus,
                "ROLLBACK_FAILED",
                "STATE_CHANGE"
        );
    }
}


package com.comviva.service;

import com.comviva.client.InventoryPairingClient;
import com.comviva.dto.InventoryPairingRequest;
import com.comviva.dto.InventoryPairingResponse;
import com.comviva.dto.PreProvCreateResponse;
import com.comviva.dto.PreProvValidationRequest;
import com.comviva.dto.ValidationResult;
import com.comviva.entity.PreProvRequest;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.List;

@ApplicationScoped
public class PreProvCreateService {

    private static final Logger LOG =
            Logger.getLogger(PreProvCreateService.class);

    private final PreProvValidationService validationService;
    private final PreProvRequestClaimService claimService;
    private final InventoryPairingClient pairingClient;
    private final PreProvPairingTransactionService transactionService;

    @Inject
    public PreProvCreateService(
            PreProvValidationService validationService,
            PreProvRequestClaimService claimService,
            InventoryPairingClient pairingClient,
            PreProvPairingTransactionService transactionService) {

        this.validationService = validationService;
        this.claimService = claimService;
        this.pairingClient = pairingClient;
        this.transactionService = transactionService;
    }

    public PreProvCreateResponse create(
            PreProvValidationRequest request,
            String dealerId) {

        // Step 1: Validate the request
        ValidationResult validation =
                validationService.validate(request, dealerId);

        if (!validation.valid()) {

            PreProvRequest rejected =
                    claimService.saveRejectedRequest(request, dealerId);

            return new PreProvCreateResponse(
                    validation.code(),
                    validation.message(),
                    rejected.requestId,
                    "REJECTED",
                    validation.checks()
            );
        }

        // Step 2: Claim the validated request
        PreProvRequest claimed =
                claimService.claimValidatedRequest(request, dealerId);

        InventoryPairingRequest pairingRequest =
                new InventoryPairingRequest(
                        request.msisdn(),
                        request.iccid()
                );

        // Step 3: Call external NMS pairing API
        InventoryPairingResponse pairingResponse;

        try {

            pairingResponse = pairingClient.pair(pairingRequest);

        } catch (Exception exception) {

            LOG.errorf(
                    exception,
                    "Inventory pairing failed for request %s",
                    claimed.requestId
            );

            claimService.markRequestRejected(
                    claimed.requestId,
                    "PPEC009",
                    "Inventory pairing API failed"
            );

            return rejectedResponse(
                    claimed.requestId,
                    "PPEC009",
                    "Inventory pairing API failed"
            );
        }

        if (pairingResponse == null || !pairingResponse.success()) {

            String message = pairingResponse == null
                    ? "Inventory pairing API returned no response"
                    : pairingResponse.message();

            claimService.markRequestRejected(
                    claimed.requestId,
                    "PPEC009",
                    message
            );

            return rejectedResponse(
                    claimed.requestId,
                    "PPEC009",
                    message
            );
        }

        // Step 4: Complete the database transaction
        try {

            transactionService.completePairing(claimed.requestId);

            return new PreProvCreateResponse(
                    "PPSC000",
                    "Pre-provisioning request accepted",
                    claimed.requestId,
                    "PAIRED",
                    List.of()
            );

        } catch (Exception exception) {

            LOG.errorf(
                    exception,
                    "Database transaction failed for request %s",
                    claimed.requestId
            );

            // Step 5: Database failed, so undo external pairing
            try {

                InventoryPairingResponse unpairResponse =
                        pairingClient.unpair(pairingRequest);

                if (unpairResponse != null && unpairResponse.success()) {

                    // Unpair succeeded: safely mark request REJECTED
                    claimService.markRequestRejected(
                            claimed.requestId,
                            "PPEC009",
                            "Database transaction failed after pairing; "
                                    + "external pairing was reversed"
                    );

                    return rejectedResponse(
                            claimed.requestId,
                            "PPEC009",
                            "Database transaction failed; "
                                    + "external pairing was reversed"
                    );
                }

                // Unpair returned an unsuccessful response
                String unpairMessage = unpairResponse == null
                        ? "Unpair API returned no response"
                        : unpairResponse.message();

                LOG.errorf(
                        "Unpair failed for request %s: %s",
                        claimed.requestId,
                        unpairMessage
                );

            } catch (Exception unpairException) {

                LOG.errorf(
                        unpairException,
                        "External unpair API failed for request %s",
                        claimed.requestId
                );
            }

            // Step 6: Unpair failed, so manual intervention is needed
            claimService.markRollbackFailed(
                    claimed.requestId,
                    "PPEC015",
                    "Database transaction failed and external "
                            + "unpair operation also failed. "
                            + "Manual intervention required."
            );

            return new PreProvCreateResponse(
                    "PPEC015",
                    "Rollback failed. Manual intervention required.",
                    claimed.requestId,
                    "ROLLBACK_FAILED",
                    List.of()
            );
        }
    }

    private PreProvCreateResponse rejectedResponse(
            String requestId,
            String code,
            String message) {

        return new PreProvCreateResponse(
                code,
                message,
                requestId,
                "REJECTED",
                List.of()
        );
    }
}

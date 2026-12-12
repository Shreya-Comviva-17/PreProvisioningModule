
package com.comviva.service;

import com.comviva.client.InventoryPairingClient;
import com.comviva.dto.*;
import com.comviva.entity.PreProvRequest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PreProvCreateServiceTest {

    @Mock
    PreProvValidationService validationService;

    @Mock
    PreProvRequestClaimService claimService;

    @Mock
    InventoryPairingClient pairingClient;

    @Mock
    PreProvPairingTransactionService transactionService;

    @InjectMocks
    PreProvCreateService createService;

    private PreProvValidationRequest request;

    private final String dealerId = "DEALER001";
    private final String requestId = "PP-20261210-000001";

    @BeforeEach
    void setUp() {
        request = new PreProvValidationRequest(
                "SO-2026-118404",
                "PREPAID",
                "628151200435",
                "89620100000004314",
                "PLAN001",
                "ONLINE",
                "Test Create API"
        );
    }

    private PreProvRequest mockPreProvRequest() {
        PreProvRequest preProvRequest = new PreProvRequest();
        preProvRequest.requestId = requestId;
        return preProvRequest;
    }

    private ValidationResult successfulValidation() {
        return new ValidationResult(
                true,
                "PPSC000",
                "Validation successful",
                List.of()
        );
    }

    private ValidationResult failedValidation() {
        return new ValidationResult(
                false,
                "PPEC007",
                "Validation failed",
                List.of()
        );
    }

    // 1. Successful Create API
    @Test
    void create_shouldSucceed_whenAllStepsSucceed() {

        when(validationService.validate(request, dealerId))
                .thenReturn(successfulValidation());

        when(claimService.claimValidatedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        when(pairingClient.pair(any(InventoryPairingRequest.class)))
                .thenReturn(new InventoryPairingResponse(
                        true, "Pairing successful"));

        doNothing().when(transactionService)
                .completePairing(requestId);

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPSC000", response.code());
        assertEquals("PAIRED", response.status());
        assertEquals(requestId, response.requestId());

        verify(validationService).validate(request, dealerId);
        verify(claimService).claimValidatedRequest(request, dealerId);
        verify(pairingClient).pair(any(InventoryPairingRequest.class));
        verify(transactionService).completePairing(requestId);

        verify(pairingClient, never()).unpair(any());
    }

    // 2. Validation failure
    @Test
    void create_shouldReject_whenValidationFails() {

        when(validationService.validate(request, dealerId))
                .thenReturn(failedValidation());

        when(claimService.saveRejectedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPEC007", response.code());
        assertEquals("REJECTED", response.status());

        verify(claimService).saveRejectedRequest(request, dealerId);

        verify(claimService, never())
                .claimValidatedRequest(any(), any());

        verify(pairingClient, never()).pair(any());

        verify(transactionService, never()).completePairing(any());
    }

    // 3. Pairing API returns failure
    @Test
    void create_shouldReject_whenPairingFails() {

        when(validationService.validate(request, dealerId))
                .thenReturn(successfulValidation());

        when(claimService.claimValidatedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        when(pairingClient.pair(any(InventoryPairingRequest.class)))
                .thenReturn(new InventoryPairingResponse(
                        false, "Pairing failed"));

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPEC009", response.code());
        assertEquals("REJECTED", response.status());

        verify(claimService).markRequestRejected(
                requestId, "PPEC009", "Pairing failed");

        verify(transactionService, never()).completePairing(any());
        verify(pairingClient, never()).unpair(any());
    }

    // 4. Pairing API throws an exception
    @Test
    void create_shouldReject_whenPairingThrowsException() {

        when(validationService.validate(request, dealerId))
                .thenReturn(successfulValidation());

        when(claimService.claimValidatedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        when(pairingClient.pair(any(InventoryPairingRequest.class)))
                .thenThrow(new RuntimeException("Pairing API unavailable"));

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPEC009", response.code());
        assertEquals("REJECTED", response.status());

        verify(claimService).markRequestRejected(
                requestId,
                "PPEC009",
                "Inventory pairing API failed"
        );

        verify(transactionService, never()).completePairing(any());
    }

    // 5. Pairing API returns null
    @Test
    void create_shouldReject_whenPairingResponseIsNull() {

        when(validationService.validate(request, dealerId))
                .thenReturn(successfulValidation());

        when(claimService.claimValidatedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        when(pairingClient.pair(any(InventoryPairingRequest.class)))
                .thenReturn(null);

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPEC009", response.code());
        assertEquals("REJECTED", response.status());

        verify(claimService).markRequestRejected(
                requestId,
                "PPEC009",
                "Inventory pairing API returned no response"
        );

        verify(transactionService, never()).completePairing(any());
    }

    // 6. Database transaction fails, unpair succeeds
    @Test
    void create_shouldReject_whenDatabaseFailsAndUnpairSucceeds() {

        when(validationService.validate(request, dealerId))
                .thenReturn(successfulValidation());

        when(claimService.claimValidatedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        when(pairingClient.pair(any(InventoryPairingRequest.class)))
                .thenReturn(new InventoryPairingResponse(true, "Paired"));

        doThrow(new RuntimeException("Database failure"))
                .when(transactionService).completePairing(requestId);

        when(pairingClient.unpair(any(InventoryPairingRequest.class)))
                .thenReturn(new InventoryPairingResponse(
                        true, "Unpair successful"));

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPEC009", response.code());
        assertEquals("REJECTED", response.status());

        verify(pairingClient).unpair(any(InventoryPairingRequest.class));

        verify(claimService).markRequestRejected(
                eq(requestId),
                eq("PPEC009"),
                contains("external pairing was reversed")
        );

        verify(claimService, never())
                .markRollbackFailed(any(), any(), any());
    }

    // 7. Database transaction fails, unpair returns failure
    @Test
    void create_shouldReturnRollbackFailed_whenUnpairFails() {

        when(validationService.validate(request, dealerId))
                .thenReturn(successfulValidation());

        when(claimService.claimValidatedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        when(pairingClient.pair(any(InventoryPairingRequest.class)))
                .thenReturn(new InventoryPairingResponse(true, "Paired"));

        doThrow(new RuntimeException("Database failure"))
                .when(transactionService).completePairing(requestId);

        when(pairingClient.unpair(any(InventoryPairingRequest.class)))
                .thenReturn(new InventoryPairingResponse(
                        false, "Unpair failed"));

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPEC015", response.code());
        assertEquals("ROLLBACK_FAILED", response.status());

        verify(claimService).markRollbackFailed(
                eq(requestId),
                eq("PPEC015"),
                contains("Manual intervention required")
        );
    }

    // 8. Database transaction fails, unpair throws exception
    @Test
    void create_shouldReturnRollbackFailed_whenUnpairThrowsException() {

        when(validationService.validate(request, dealerId))
                .thenReturn(successfulValidation());

        when(claimService.claimValidatedRequest(request, dealerId))
                .thenReturn(mockPreProvRequest());

        when(pairingClient.pair(any(InventoryPairingRequest.class)))
                .thenReturn(new InventoryPairingResponse(true, "Paired"));

        doThrow(new RuntimeException("Database failure"))
                .when(transactionService).completePairing(requestId);

        when(pairingClient.unpair(any(InventoryPairingRequest.class)))
                .thenThrow(new RuntimeException("Unpair API unavailable"));

        PreProvCreateResponse response =
                createService.create(request, dealerId);

        assertEquals("PPEC015", response.code());
        assertEquals("ROLLBACK_FAILED", response.status());

        verify(claimService).markRollbackFailed(
                eq(requestId),
                eq("PPEC015"),
                contains("Manual intervention required")
        );
    }
}

package com.comviva.validator;

import com.comviva.config.PreProvSettingsService;
import com.comviva.dto.PreProvValidationRequest;
import com.comviva.dto.ValidationIssue;
import com.comviva.dto.ValidationResult;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.SimInventory;
import com.comviva.repository.ModuleParameterRepository;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.PreProvRequestRepository;
import com.comviva.repository.SimInventoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreProvValidatorTest {

    private static final String MSISDN = "628151200431";
    private static final String ICCID = "89620100000004311";
    private static final String DEALER_ID = "DEALER001";

    private final StubMsisdnRepository msisdnRepository =
            new StubMsisdnRepository();
    private final StubSimRepository simRepository =
            new StubSimRepository();
    private final StubRequestRepository requestRepository =
            new StubRequestRepository();

    private PreProvValidator validator;

    @BeforeEach
    void setUp() {
        msisdnRepository.records.clear();
        simRepository.records.clear();
        requestRepository.openMsisdns.clear();
        requestRepository.openIccids.clear();

        MsisdnInventory msisdn = new MsisdnInventory();
        msisdn.msisdn = MSISDN;
        msisdn.status = 2;
        msisdn.lineOfBusiness = "MOBILE";
        msisdn.reservedDealerId = null;
        msisdn.pairedIccid = null;
        msisdnRepository.records.put(MSISDN, msisdn);

        SimInventory sim = new SimInventory();
        sim.iccid = ICCID;
        sim.status = 2;
        sim.lineOfBusiness = "MOBILE";
        sim.pairedMsisdn = null;
        simRepository.records.put(ICCID, sim);

        PreProvSettingsService settings = new PreProvSettingsService(
                new ModuleParameterRepository()) {
            @Override
            public Set<Integer> getAllowedMsisdnStatuses() {
                return Set.of(2, 6);
            }

            @Override
            public Set<Integer> getAllowedSimStatuses() {
                return Set.of(2);
            }

            @Override
            public int getIccidLength() {
                return 17;
            }
        };

        validator = new PreProvValidator(
                msisdnRepository,
                simRepository,
                requestRepository,
                settings
        );
    }

    @Test
    void acceptsValidRequestAndMatchingDealerReservation() {
        MsisdnInventory msisdn = msisdnRepository.records.get(MSISDN);
        msisdn.status = 6;
        msisdn.reservedDealerId = DEALER_ID;

        ValidationResult result = validate(validRequest(), DEALER_ID);

        assertTrue(result.valid());
        assertTrue(result.checks().stream().allMatch(ValidationIssue::passed));
    }

    @Test
    void rejectsMissingOrderId() {
        ValidationResult result = validate(request(null, MSISDN, ICCID), DEALER_ID);

        assertFailure(result, "ORDER_ID", "PPEC020");
    }

    @Test
    void rejectsUnknownMsisdn() {
        ValidationResult result = validate(
                request("ORDER-1", "999999999999", ICCID),
                DEALER_ID
        );

        assertFailure(result, "MSISDN_EXISTS", "PPEC001");
    }

    @Test
    void rejectsMsisdnWithDisallowedStatus() {
        msisdnRepository.records.get(MSISDN).status = 3;

        ValidationResult result = validate(validRequest(), DEALER_ID);

        assertFailure(result, "MSISDN_STATUS", "PPEC002");
    }

    @Test
    void rejectsReservationForAnotherDealer() {
        MsisdnInventory msisdn = msisdnRepository.records.get(MSISDN);
        msisdn.status = 6;
        msisdn.reservedDealerId = "DEALER002";

        ValidationResult result = validate(validRequest(), DEALER_ID);

        assertFailure(result, "DEALER_RESERVATION", "PPEC008");
    }

    @Test
    void rejectsInvalidIccidFormat() {
        ValidationResult result = validate(
                request("ORDER-1", MSISDN, "8962010000000431X"),
                DEALER_ID
        );

        assertFailure(result, "ICCID_FORMAT", "PPEC019");
    }

    @Test
    void rejectsUnknownSim() {
        ValidationResult result = validate(
                request("ORDER-1", MSISDN, "89620100000004312"),
                DEALER_ID
        );

        assertFailure(result, "SIM_EXISTS", "PPEC003");
    }

    @Test
    void rejectsSimWithDisallowedStatus() {
        simRepository.records.get(ICCID).status = 3;

        ValidationResult result = validate(validRequest(), DEALER_ID);

        assertFailure(result, "SIM_STATUS", "PPEC004");
    }

    @Test
    void rejectsOpenRequestsForMsisdnAndSim() {
        requestRepository.openMsisdns.add(MSISDN);
        requestRepository.openIccids.add(ICCID);

        ValidationResult result = validate(validRequest(), DEALER_ID);

        assertFailure(result, "MSISDN_DUPLICATE_REQUEST", "PPEC005");
        assertFailure(result, "SIM_DUPLICATE_REQUEST", "PPEC006");
    }

    @Test
    void rejectsAlreadyPairedMsisdnAndSim() {
        msisdnRepository.records.get(MSISDN).pairedIccid = "existing-iccid";
        simRepository.records.get(ICCID).pairedMsisdn = "existing-msisdn";

        ValidationResult result = validate(validRequest(), DEALER_ID);

        assertFailure(result, "MSISDN_DUPLICATE_REQUEST", "PPEC005");
        assertFailure(result, "SIM_DUPLICATE_REQUEST", "PPEC006");
    }

    @Test
    void rejectsMismatchedLinesOfBusiness() {
        simRepository.records.get(ICCID).lineOfBusiness = "FIXLINE";

        ValidationResult result = validate(validRequest(), DEALER_ID);

        assertFailure(result, "LINE_OF_BUSINESS", "PPEC007");
    }

    private ValidationResult validate(
            PreProvValidationRequest request,
            String dealerId) {
        return validator.validate(request, dealerId);
    }

    private static PreProvValidationRequest validRequest() {
        return request("ORDER-1", MSISDN, ICCID);
    }

    private static PreProvValidationRequest request(
            String orderId,
            String msisdn,
            String iccid) {
        return new PreProvValidationRequest(
                orderId,
                "PAIR_PREACT",
                msisdn,
                iccid,
                null,
                "PORTAL",
                null
        );
    }

    private static void assertFailure(
            ValidationResult result,
            String check,
            String expectedCode) {
        ValidationIssue issue = result.checks().stream()
                .filter(candidate -> candidate.check().equals(check))
                .findFirst()
                .orElseThrow();

        assertFalse(issue.passed(), check);
        assertEquals(expectedCode, issue.code(), check);
        assertFalse(result.valid());
    }

    private static class StubMsisdnRepository
            extends MsisdnInventoryRepository {
        private final Map<String, MsisdnInventory> records = new HashMap<>();

        @Override
        public Optional<MsisdnInventory> findByMsisdn(String msisdn) {
            return Optional.ofNullable(records.get(msisdn));
        }
    }

    private static class StubSimRepository extends SimInventoryRepository {
        private final Map<String, SimInventory> records = new HashMap<>();

        @Override
        public Optional<SimInventory> findByIccid(String iccid) {
            return Optional.ofNullable(records.get(iccid));
        }
    }

    private static class StubRequestRepository
            extends PreProvRequestRepository {
        private final Set<String> openMsisdns = new HashSet<>();
        private final Set<String> openIccids = new HashSet<>();

        @Override
        public boolean hasOpenRequestForMsisdn(String msisdn) {
            return openMsisdns.contains(msisdn);
        }

        @Override
        public boolean hasOpenRequestForIccid(String iccid) {
            return openIccids.contains(iccid);
        }
    }
}

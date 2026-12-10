
package com.comviva.validator;

import com.comviva.config.PreProvSettingsService;
import com.comviva.dto.PreProvValidationRequest;
import com.comviva.dto.ValidationIssue;
import com.comviva.dto.ValidationResult;
import com.comviva.error.PreProvErrorCode;
import com.comviva.entity.MsisdnInventory;
import com.comviva.entity.SimInventory;
import com.comviva.repository.MsisdnInventoryRepository;
import com.comviva.repository.PreProvRequestRepository;
import com.comviva.repository.SimInventoryRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@ApplicationScoped
public class PreProvValidator {

    private static final Pattern DIGITS_ONLY =
            Pattern.compile("^[0-9]+$");

    private final MsisdnInventoryRepository msisdnRepository;
    private final SimInventoryRepository simRepository;
    private final PreProvRequestRepository requestRepository;
    private final PreProvSettingsService settingsService;

    @Inject
    public PreProvValidator(
            MsisdnInventoryRepository msisdnRepository,
            SimInventoryRepository simRepository,
            PreProvRequestRepository requestRepository,
            PreProvSettingsService settingsService) {

        this.msisdnRepository = msisdnRepository;
        this.simRepository = simRepository;
        this.requestRepository = requestRepository;
        this.settingsService = settingsService;
    }

    public ValidationResult validate(
            PreProvValidationRequest request,
            String requestingDealerId) {

        List<ValidationIssue> issues = new ArrayList<>();

        if (request == null) {
            addFailure(
                    issues,
                    "REQUEST",
                    PreProvErrorCode.REQUIRED_INPUT_MISSING.code(),
                    "Validation request is required"
            );

            return buildResult(issues);
        }

        // Read configuration once for this validation.
        Set<Integer> allowedMsisdnStatuses =
                settingsService.getAllowedMsisdnStatuses();

        Set<Integer> allowedSimStatuses =
                settingsService.getAllowedSimStatuses();

        int expectedIccidLength =
                settingsService.getIccidLength();

        String orderId = normalize(request.orderId());
        String msisdn = normalize(request.msisdn());
        String iccid = normalize(request.iccid());

        // Fetch inventory records once.
        MsisdnInventory msisdnRecord = null;
        SimInventory simRecord = null;

        if (msisdn != null) {
            msisdnRecord = msisdnRepository
                    .findByMsisdn(msisdn)
                    .orElse(null);
        }

        if (iccid != null) {
            simRecord = simRepository
                    .findByIccid(iccid)
                    .orElse(null);
        }

        // 1. Order ID validation.
        checkOrderId(orderId, issues);

        // 2. MSISDN existence.
        checkMsisdnExists(msisdnRecord, issues);

        // 3. MSISDN status.
        checkMsisdnStatus(
                msisdnRecord,
                allowedMsisdnStatuses,
                issues
        );

        // 4. Dealer reservation.
        checkDealerReservation(
                msisdnRecord,
                requestingDealerId,
                issues
        );

        // 5. ICCID format and length.
        checkIccidFormat(
                iccid,
                expectedIccidLength,
                issues
        );

        // 6. SIM existence.
        checkSimExists(simRecord, issues);

        // 7. SIM status.
        checkSimStatus(
                simRecord,
                allowedSimStatuses,
                issues
        );

        // 8. Existing open requests and existing pairing.
        checkDuplicateRequests(
                msisdn,
                iccid,
                msisdnRecord,
                simRecord,
                issues
        );

        // 9. Line of business.
        checkLineOfBusiness(
                msisdnRecord,
                simRecord,
                issues
        );

        return buildResult(issues);
    }

    private void checkOrderId(
            String orderId,
            List<ValidationIssue> issues) {

        if (orderId == null) {
            addFailure(
                    issues,
                    "ORDER_ID",
                    PreProvErrorCode.REQUIRED_INPUT_MISSING.code(),
                    "Order ID is required"
            );
        } else {
            addSuccess(
                    issues,
                    "ORDER_ID",
                    "Order ID is provided"
            );
        }
    }

    private void checkMsisdnExists(
            MsisdnInventory record,
            List<ValidationIssue> issues) {

        if (record == null) {
            addFailure(
                    issues,
                    "MSISDN_EXISTS",
                    PreProvErrorCode.MSISDN_NOT_FOUND.code(),
                    "MSISDN not found"
            );
        } else {
            addSuccess(
                    issues,
                    "MSISDN_EXISTS",
                    "MSISDN exists"
            );
        }
    }

    private void checkMsisdnStatus(
            MsisdnInventory record,
            Set<Integer> allowedStatuses,
            List<ValidationIssue> issues) {

        if (record == null) {
            addSkipped(issues, "MSISDN_STATUS",
                    "Cannot check status because MSISDN was not found");
            return;
        }

        if (record.status == null
                || !allowedStatuses.contains(record.status)) {

            addFailure(
                    issues,
                    "MSISDN_STATUS",
                    PreProvErrorCode.MSISDN_STATUS_INVALID.code(),
                    "MSISDN is not in an allowed status"
            );
        } else {
            addSuccess(
                    issues,
                    "MSISDN_STATUS",
                    "MSISDN status is allowed"
            );
        }
    }

    private void checkDealerReservation(
            MsisdnInventory record,
            String requestingDealerId,
            List<ValidationIssue> issues) {

        if (record == null) {
            addSkipped(issues, "DEALER_RESERVATION",
                    "Cannot check dealer reservation because MSISDN was not found");
            return;
        }

        if (record.status != null && record.status == 6) {

            boolean sameDealer =
                    requestingDealerId != null
                    && record.reservedDealerId != null
                    && record.reservedDealerId.equalsIgnoreCase(
                            requestingDealerId
                    );

            if (!sameDealer) {
                addFailure(
                        issues,
                        "DEALER_RESERVATION",
                        PreProvErrorCode.DEALER_RESERVATION_CONFLICT.code(),
                        "MSISDN is reserved for another dealer"
                );
                return;
            }
        }

        addSuccess(
                issues,
                "DEALER_RESERVATION",
                "Dealer reservation is valid"
        );
    }

    private void checkIccidFormat(
            String iccid,
            int expectedLength,
            List<ValidationIssue> issues) {

        boolean valid = iccid != null
                && DIGITS_ONLY.matcher(iccid).matches()
                && iccid.length() == expectedLength;

        if (!valid) {
            addFailure(
                    issues,
                    "ICCID_FORMAT",
                    PreProvErrorCode.ICCID_FORMAT_INVALID.code(),
                    "ICCID format or length is invalid"
            );
        } else {
            addSuccess(
                    issues,
                    "ICCID_FORMAT",
                    "ICCID format and length are valid"
            );
        }
    }

    private void checkSimExists(
            SimInventory record,
            List<ValidationIssue> issues) {

        if (record == null) {
            addFailure(
                    issues,
                    "SIM_EXISTS",
                    PreProvErrorCode.SIM_NOT_FOUND.code(),
                    "SIM not found"
            );
        } else {
            addSuccess(
                    issues,
                    "SIM_EXISTS",
                    "SIM exists"
            );
        }
    }

    private void checkSimStatus(
            SimInventory record,
            Set<Integer> allowedStatuses,
            List<ValidationIssue> issues) {

        if (record == null) {
            addSkipped(issues, "SIM_STATUS",
                    "Cannot check status because SIM was not found");
            return;
        }

        if (record.status == null
                || !allowedStatuses.contains(record.status)) {

            addFailure(
                    issues,
                    "SIM_STATUS",
                    PreProvErrorCode.SIM_STATUS_INVALID.code(),
                    "SIM is not in an allowed status"
            );
        } else {
            addSuccess(
                    issues,
                    "SIM_STATUS",
                    "SIM status is allowed"
            );
        }
    }

    private void checkDuplicateRequests(
            String msisdn,
            String iccid,
            MsisdnInventory msisdnRecord,
            SimInventory simRecord,
            List<ValidationIssue> issues) {

        boolean msisdnHasOpenRequest =
                msisdn != null
                && requestRepository.hasOpenRequestForMsisdn(msisdn);

        boolean msisdnAlreadyPaired =
                msisdnRecord != null
                && (hasText(msisdnRecord.pairedIccid)
                    || (msisdnRecord.status != null
                        && msisdnRecord.status == 3));

        if (msisdnHasOpenRequest || msisdnAlreadyPaired) {
            addFailure(
                    issues,
                    "MSISDN_DUPLICATE_REQUEST",
                    PreProvErrorCode.MSISDN_DUPLICATE_REQUEST.code(),
                    "MSISDN has an open pre-provisioning request or is already paired"
            );
        } else if (msisdn == null) {
            addSkipped(issues, "MSISDN_DUPLICATE_REQUEST",
                    "MSISDN was not provided");
        } else {
            addSuccess(
                    issues,
                    "MSISDN_DUPLICATE_REQUEST",
                    "No open request or existing pairing for MSISDN"
            );
        }

        boolean iccidHasOpenRequest =
                iccid != null
                && requestRepository.hasOpenRequestForIccid(iccid);

        boolean simAlreadyPaired =
                simRecord != null
                && hasText(simRecord.pairedMsisdn);

        if (iccidHasOpenRequest || simAlreadyPaired) {
            addFailure(
                    issues,
                    "SIM_DUPLICATE_REQUEST",
                    PreProvErrorCode.SIM_DUPLICATE_REQUEST.code(),
                    "SIM has an open pre-provisioning request or is already paired"
            );
        } else if (iccid == null) {
            addSkipped(issues, "SIM_DUPLICATE_REQUEST",
                    "ICCID was not provided");
        } else {
            addSuccess(
                    issues,
                    "SIM_DUPLICATE_REQUEST",
                    "No open request or existing pairing for SIM"
            );
        }
    }

    private void checkLineOfBusiness(
            MsisdnInventory msisdn,
            SimInventory sim,
            List<ValidationIssue> issues) {

        if (msisdn == null || sim == null) {
            addSkipped(issues, "LINE_OF_BUSINESS",
                    "Cannot compare LOB because inventory records are missing");
            return;
        }

        boolean matches =
                msisdn.lineOfBusiness != null
                && sim.lineOfBusiness != null
                && msisdn.lineOfBusiness.equalsIgnoreCase(
                        sim.lineOfBusiness
                );

        if (!matches) {
            addFailure(
                    issues,
                    "LINE_OF_BUSINESS",
                    PreProvErrorCode.LINE_OF_BUSINESS_MISMATCH.code(),
                    "Line of business of MSISDN and SIM do not match"
            );
        } else {
            addSuccess(
                    issues,
                    "LINE_OF_BUSINESS",
                    "MSISDN and SIM line of business match"
            );
        }
    }

    private void addSuccess(
            List<ValidationIssue> issues,
            String check,
            String message) {

        issues.add(new ValidationIssue(
                check, true, null, message
        ));
    }

    private void addFailure(
            List<ValidationIssue> issues,
            String check,
            String code,
            String message) {

        issues.add(new ValidationIssue(
                check, false, code, message
        ));
    }

    private void addSkipped(
            List<ValidationIssue> issues,
            String check,
            String message) {

        issues.add(new ValidationIssue(
                check, false, null, message
        ));
    }

    private ValidationResult buildResult(
            List<ValidationIssue> issues) {

        boolean valid = issues.stream()
                .noneMatch(issue -> !issue.passed()
                        && issue.code() != null);

        // String code = valid
        //         ? "PPSC000"
        //         : issues.stream()
        //                 .filter(issue -> !issue.passed()
        //                         && issue.code() != null)
        //                 .findFirst()
        //                 .map(ValidationIssue::code)
        //                 .orElse("PPEC020");
        String code = valid
        ? null
        : issues.stream()
                .filter(issue -> !issue.passed()
                        && issue.code() != null)
                .findFirst()
                .map(ValidationIssue::code)
                .orElse(null);

        String message = valid
                ? "All applicable validations passed"
                : "One or more validations failed";

        return new ValidationResult(
                valid,
                code,
                message,
                issues
        );
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

package com.comviva.error;

import jakarta.ws.rs.core.Response;

public enum PreProvErrorCode {
    MSISDN_NOT_FOUND("PPEC001", Response.Status.NOT_FOUND.getStatusCode()),
    MSISDN_STATUS_INVALID("PPEC002", 422),
    SIM_NOT_FOUND("PPEC003", Response.Status.NOT_FOUND.getStatusCode()),
    SIM_STATUS_INVALID("PPEC004", 422),
    MSISDN_DUPLICATE_REQUEST("PPEC005", Response.Status.CONFLICT.getStatusCode()),
    SIM_DUPLICATE_REQUEST("PPEC006", Response.Status.CONFLICT.getStatusCode()),
    LINE_OF_BUSINESS_MISMATCH("PPEC007", 422),
    DEALER_RESERVATION_CONFLICT("PPEC008", Response.Status.FORBIDDEN.getStatusCode()),
    ICCID_FORMAT_INVALID("PPEC019", 422),
    REQUIRED_INPUT_MISSING("PPEC020", Response.Status.BAD_REQUEST.getStatusCode());

    private final String code;
    private final int httpStatus;

    PreProvErrorCode(String code, int httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public String code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public static int httpStatusFor(String code) {
        if (code != null) {
            for (PreProvErrorCode errorCode : values()) {
                if (errorCode.code.equals(code)) {
                    return errorCode.httpStatus;
                }
            }
        }

        return Response.Status.BAD_REQUEST.getStatusCode();
    }
}

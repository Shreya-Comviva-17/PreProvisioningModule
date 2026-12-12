
package com.comviva.dto;

import java.util.List;

public record PreProvCreateResponse(
        String code,
        String message,
        String requestId,
        String status,
        List<ValidationIssue> failedChecks
) {
    public PreProvCreateResponse {
        failedChecks = failedChecks == null
                ? List.of()
                : List.copyOf(failedChecks);
    }
}

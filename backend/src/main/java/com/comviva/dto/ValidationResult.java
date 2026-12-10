
package com.comviva.dto;

import java.util.List;

public record ValidationResult(
        boolean valid,
        String code,
        String message,
        List<ValidationIssue> checks
) {
    public ValidationResult {
        checks = List.copyOf(checks);
    }
}

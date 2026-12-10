
package com.comviva.dto;

public record ValidationIssue(
        String check,
        boolean passed,
        String code,
        String message
) {
}

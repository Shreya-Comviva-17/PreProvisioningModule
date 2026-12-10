
package com.comviva.service;

import com.comviva.dto.PreProvValidationRequest;
import com.comviva.dto.ValidationResult;
import com.comviva.validator.PreProvValidator;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class PreProvValidationService {

    private final PreProvValidator validator;

    @Inject
    public PreProvValidationService(PreProvValidator validator) {
        this.validator = validator;
    }

    public ValidationResult validate(
            PreProvValidationRequest request,
            String dealerId) {

        return validator.validate(request, dealerId);
    }
}

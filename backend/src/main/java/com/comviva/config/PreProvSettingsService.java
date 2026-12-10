
package com.comviva.config;

import com.comviva.entity.ModuleParameter;
import com.comviva.repository.ModuleParameterRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class PreProvSettingsService {

    private static final String MODULE_ID = "PREPV";

    private final ModuleParameterRepository repository;

    @Inject
    public PreProvSettingsService(
            ModuleParameterRepository repository) {
        this.repository = repository;
    }

    public Set<Integer> getAllowedMsisdnStatuses() {
        return getIntegerSet("PREPROV_ALLOWED_MSISDN_STATUS");
    }

    public Set<Integer> getAllowedSimStatuses() {
        return getIntegerSet("PREPROV_ALLOWED_SIM_STATUS");
    }

    public int getIccidLength() {
        String value = getRequiredValue("PREPROV_ICCID_LENGTH");

        try {
            int length = Integer.parseInt(value.trim());

            if (length <= 0) {
                throw new IllegalStateException(
                        "PREPROV_ICCID_LENGTH must be positive"
                );
            }

            return length;

        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Invalid PREPROV_ICCID_LENGTH configuration",
                    exception
            );
        }
    }

    private Set<Integer> getIntegerSet(String parameterName) {
        String value = getRequiredValue(parameterName);

        try {
            Set<Integer> statuses = Arrays.stream(value.split(","))
                    .map(String::trim)
                    .filter(status -> !status.isEmpty())
                    .map(Integer::parseInt)
                    .collect(Collectors.toUnmodifiableSet());

            if (statuses.isEmpty()) {
                throw new IllegalStateException(
                        parameterName + " cannot be empty"
                );
            }

            return statuses;

        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Invalid configuration for " + parameterName,
                    exception
            );
        }
    }

    private String getRequiredValue(String parameterName) {
        ModuleParameter parameter = repository
                .findParameter(MODULE_ID, parameterName)
                .orElseThrow(() -> new IllegalStateException(
                        "Missing module parameter: " + parameterName
                ));

        if (parameter.paramValue == null
                || parameter.paramValue.isBlank()) {
            throw new IllegalStateException(
                    "Empty module parameter: " + parameterName
            );
        }

        return parameter.paramValue;
    }
}

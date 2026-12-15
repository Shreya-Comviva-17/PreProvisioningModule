
package com.comviva.config;

import com.comviva.entity.ModuleParameter;
import com.comviva.repository.ModuleParameterRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Arrays;
import java.util.List;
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
        return getPositiveInteger("PREPROV_ICCID_LENGTH");
    }

    public int getMaxAttempts() {
        return getPositiveInteger("PREPROV_MAX_ATTEMPTS");
    }
    public String getStatusTopic() {
        return getRequiredValue("PREPROV_STATUS_TOPIC").trim();
    }

    public List<Integer> getRetryBackoffSeconds() {
        String value = getRequiredValue(
                "PREPROV_RETRY_BACKOFF_SEC");

        try {
            List<Integer> delays = Arrays.stream(value.split(","))
                    .map(String::trim)
                    .map(Integer::parseInt)
                    .toList();

            if (delays.isEmpty()
                    || delays.stream().anyMatch(delay -> delay <= 0)) {
                throw new IllegalStateException(
                        "Retry delays must be positive");
            }

            return delays;

        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Invalid PREPROV_RETRY_BACKOFF_SEC configuration",
                    exception);
        }
    }

    public boolean isRollbackOnFailEnabled() {
        String value = getRequiredValue(
                "PREPROV_ROLLBACK_ON_FAIL");

        if ("Y".equalsIgnoreCase(value.trim())) {
            return true;
        }

        if ("N".equalsIgnoreCase(value.trim())) {
            return false;
        }

        throw new IllegalStateException(
                "PREPROV_ROLLBACK_ON_FAIL must be Y or N");
    }

    public int getRetryDelaySeconds(int currentAttempt) {

        List<Integer> delays = getRetryBackoffSeconds();

        int index = currentAttempt - 1;

        if (index < 0 || index >= delays.size()) {
            throw new IllegalStateException(
                    "No retry delay configured for attempt "
                            + currentAttempt);
        }

        return delays.get(index);
    }

    private int getPositiveInteger(String parameterName) {

        String value = getRequiredValue(parameterName);

        try {
            int number = Integer.parseInt(value.trim());

            if (number <= 0) {
                throw new IllegalStateException(
                        parameterName + " must be positive");
            }

            return number;

        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Invalid configuration for " + parameterName,
                    exception);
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
                        parameterName + " cannot be empty");
            }

            return statuses;

        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Invalid configuration for " + parameterName,
                    exception);
        }
    }

    private String getRequiredValue(String parameterName) {

        ModuleParameter parameter = repository
                .findParameter(MODULE_ID, parameterName)
                .orElseThrow(() -> new IllegalStateException(
                        "Missing module parameter: " + parameterName));

        if (parameter.paramValue == null
                || parameter.paramValue.isBlank()) {
            throw new IllegalStateException(
                    "Empty module parameter: " + parameterName);
        }

        return parameter.paramValue;
    }
}

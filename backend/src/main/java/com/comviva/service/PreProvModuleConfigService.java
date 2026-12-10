package com.comviva.service;

import com.comviva.entity.ModuleParameter;
import com.comviva.repository.ModuleParameterRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class PreProvModuleConfigService {

    private final ModuleParameterRepository repository;

    @Inject
    public PreProvModuleConfigService(
            ModuleParameterRepository repository) {
        this.repository = repository;
    }

    public String getRequestTopic() {

        ModuleParameter parameter = repository.findParameter(
                "PREPV",
                "PREPROV_REQUEST_TOPIC"
        ).orElseThrow(() ->
                new IllegalStateException(
                        "PREPROV_REQUEST_TOPIC configuration is missing"
                )
        );

        if (parameter.paramValue == null ||
                parameter.paramValue.isBlank()) {
            throw new IllegalStateException(
                    "PREPROV_REQUEST_TOPIC configuration is empty"
            );
        }

        return parameter.paramValue;
    }
    public String getResultTopic() {
        ModuleParameter parameter = repository.findParameter(
                "PREPV",
                "PREPROV_RESULT_TOPIC"
        ).orElseThrow(() ->
                new IllegalStateException(
                        "PREPROV_RESULT_TOPIC configuration is missing"
                )
        );

        if (parameter.paramValue == null ||
                parameter.paramValue.isBlank()) {
            throw new IllegalStateException(
                    "PREPROV_RESULT_TOPIC configuration is empty"
            );
        }

        return parameter.paramValue;
    }
}

package com.comviva.resources;

import com.comviva.dto.PreProvValidationRequest;
import com.comviva.dto.ValidationResult;
import com.comviva.error.PreProvErrorCode;
import com.comviva.service.PreProvValidationService;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.jboss.logging.Logger;

import java.util.Map;

@Path("/api/v1/nms/preprov")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class PreProvResource {

    private static final Logger LOGGER =
            Logger.getLogger(PreProvResource.class);

    private final PreProvValidationService validationService;

    @Inject
    public PreProvResource(
            PreProvValidationService validationService) {
        this.validationService = validationService;
    }

    @POST
    @Path("/validate")
    public Response validate(
            PreProvValidationRequest request,
            @HeaderParam("requestId") String requestId,
            @HeaderParam("X-Dealer-Id") String dealerId) {

        // Validate request ID header
        if (requestId == null || requestId.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of(
                            "code", PreProvErrorCode.REQUIRED_INPUT_MISSING.code(),
                            "message", "requestId header is required"
                    ))
                    .build();
        }

        LOGGER.infof(
                "PreProv validation started. requestId=%s",
                requestId
        );

        // Execute PreProv validations
        ValidationResult result =
                validationService.validate(request, dealerId);

        LOGGER.infof(
                "PreProv validation completed. requestId=%s, valid=%s",
                requestId,
                result.valid()
        );

        // All validations passed
        if (result.valid()) {
            return Response.ok(result).build();
        }

        // Return HTTP status according to validation error code
        int httpStatus = PreProvErrorCode.httpStatusFor(result.code());

        return Response.status(httpStatus)
                .entity(result)
                .build();
    }
}


package com.comviva.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PreProvValidationRequest(

        @JsonProperty("orderId")
        String orderId,

        @JsonProperty("productionType")
        String productionType,

        @JsonProperty("msisdn")
        String msisdn,

        @JsonProperty("iccid")
        String iccid,

        @JsonProperty("planCode")
        String planCode,

        @JsonProperty("channel")
        String channel,

        @JsonProperty("remarks")
        String remarks
) {
}

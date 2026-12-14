
package com.comviva.dto;

public record PreProvStatusMessage(

        String correlationId,

        String orderId,

        String msisdn,

        String iccid,

        String status,

        Integer attempt,

        String resultCode,

        String eventTime

) {
}

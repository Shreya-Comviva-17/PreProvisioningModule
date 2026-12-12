
package com.comviva.dto;

import java.util.List;

public record PreProvResultMessage(

        String eventId,

        String eventType,

        String correlationId,

        Integer attempt,

        String status,

        Boolean retryable,

        String resultCode,

        String resultMessage,

        List<NetworkElementResult> networkElements

) {

    public record NetworkElementResult(

            String name,

            String status,

            String code

    ) {
    }
}

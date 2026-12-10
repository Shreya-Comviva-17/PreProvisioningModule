package com.comviva.error;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PreProvErrorCodeTest {

    @Test
    void mapsKnownCodesToTheirHttpStatuses() {
        assertAll(
                () -> assertEquals(404, PreProvErrorCode.httpStatusFor("PPEC001")),
                () -> assertEquals(422, PreProvErrorCode.httpStatusFor("PPEC002")),
                () -> assertEquals(404, PreProvErrorCode.httpStatusFor("PPEC003")),
                () -> assertEquals(422, PreProvErrorCode.httpStatusFor("PPEC004")),
                () -> assertEquals(409, PreProvErrorCode.httpStatusFor("PPEC005")),
                () -> assertEquals(409, PreProvErrorCode.httpStatusFor("PPEC006")),
                () -> assertEquals(422, PreProvErrorCode.httpStatusFor("PPEC007")),
                () -> assertEquals(403, PreProvErrorCode.httpStatusFor("PPEC008")),
                () -> assertEquals(422, PreProvErrorCode.httpStatusFor("PPEC019")),
                () -> assertEquals(400, PreProvErrorCode.httpStatusFor("PPEC020"))
        );
    }

    @Test
    void defaultsUnknownOrMissingCodesToBadRequest() {
        assertAll(
                () -> assertEquals(400, PreProvErrorCode.httpStatusFor("UNKNOWN")),
                () -> assertEquals(400, PreProvErrorCode.httpStatusFor(null))
        );
    }
}

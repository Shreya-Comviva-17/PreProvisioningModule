
package com.comviva;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class PreProvResourceTest {

    private static final String ENDPOINT =
            "/api/v1/nms/preprov/validate";

    private static final String VALID_MSISDN =
            "628151200431";

    private static final String VALID_ICCID =
            "89620100000004311";

    private static final String VALID_REQUEST = """
        {
            "orderId": "SO-2026-118402",
            "productionType": "PAIR_PREACT",
            "msisdn": "628151200431",
            "iccid": "89620100000004311",
            "channel": "PORTAL",
            "remarks": "Automated PreProv validation test"
        }
        """;

    private String requestId() {
        return java.util.UUID.randomUUID().toString();
    }

    @Test
    void shouldReturn200ForValidRequest() {

        given()
            .contentType(ContentType.JSON)
            .header("requestId", requestId())
            .header("X-Dealer-Id", "DEALER001")
            .body(VALID_REQUEST)
        .when()
            .post(ENDPOINT)
        .then()
            .statusCode(200)
            .body("valid", is(true))
            .body("checks", not(empty()))
            .body("checks.passed", everyItem(is(true)));
    }

    @Test
    void shouldRejectNonExistingMsisdn() {

        String invalidRequest = """
            {
                "orderId": "SO-2026-118403",
                "productionType": "PAIR_PREACT",
                "msisdn": "999999999999",
                "iccid": "89620100000004311",
                "channel": "PORTAL",
                "remarks": "Testing invalid MSISDN"
            }
            """;

        given()
            .contentType(ContentType.JSON)
            .header("requestId", requestId())
            .header("X-Dealer-Id", "DEALER001")
            .body(invalidRequest)
        .when()
            .post(ENDPOINT)
        .then()
            .statusCode(404)
            .body("valid", is(false))
            .body("checks.check", hasItem("MSISDN_EXISTS"));
    }
}

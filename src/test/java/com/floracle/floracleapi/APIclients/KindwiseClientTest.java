package com.floracle.floracleapi.APIclients;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Uses a fake Kindwise server: no real calls, no credits spent. */
class KindwiseClientTest {

    private static final String KEY = "test-key-not-real";
    private static final String HEALTH_URL =
            "https://plant.id/api/v3/health_assessment?details=local_name,description,treatment,url,is_harmful";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer kindwise = MockRestServiceServer.bindTo(builder).build();
    private final KindwiseClient client = new KindwiseClient(KEY, builder);

    private final byte[] photo = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02};

    @Test
    void healthAssessment_sendsKeyHeaderAndPlainBase64() {
        kindwise.expect(once(), requestTo(HEALTH_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Api-Key", KEY))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.images[0]").value(Base64.getEncoder().encodeToString(photo)))
                .andRespond(withSuccess("{\"result\":{\"is_healthy\":{\"binary\":true}}}",
                        MediaType.APPLICATION_JSON));

        KindwiseClient.Response res = client.healthAssessment(photo);

        assertTrue(res.ok());
        assertTrue(res.body().path("result").path("is_healthy").path("binary").asBoolean());
        kindwise.verify();
    }

    @Test
    void healthAssessment_handsBackAnErrorStatusWithoutRetrying() {
        // once(): a second request (a retry) would make the fake server fail the test.
        kindwise.expect(once(), requestTo(HEALTH_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("raw kindwise text"));

        KindwiseClient.Response res = client.healthAssessment(photo);

        assertEquals(429, res.status());
        assertFalse(res.ok());
        assertNull(res.body(), "Kindwise's error text must not be passed on");
        kindwise.verify();
    }

    @Test
    void healthAssessment_serverErrorIsNotRetried() {
        kindwise.expect(once(), requestTo(HEALTH_URL)).andRespond(withServerError());

        assertEquals(500, client.healthAssessment(photo).status());
        kindwise.verify();
    }

    @Test
    void remainingCredits_readsRemainingTotal() {
        kindwise.expect(once(), requestTo("https://plant.id/api/v3/usage_info"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Api-Key", KEY))
                .andRespond(withSuccess("{\"remaining\":{\"day\":null,\"total\":87}}",
                        MediaType.APPLICATION_JSON));

        assertEquals(87, client.remainingCredits());
        kindwise.verify();
    }

    @Test
    void remainingCredits_throwsWhenTheNumberIsMissing() {
        kindwise.expect(once(), requestTo("https://plant.id/api/v3/usage_info"))
                .andRespond(withSuccess("{\"remaining\":{\"total\":null}}", MediaType.APPLICATION_JSON));

        assertThrows(IllegalStateException.class, client::remainingCredits);
    }

    @Test
    void remainingCredits_throwsWhenKindwiseFails() {
        kindwise.expect(once(), requestTo("https://plant.id/api/v3/usage_info"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThrows(RuntimeException.class, client::remainingCredits);
        kindwise.verify();
    }

    @Test
    void noKey_failsBeforeCallingKindwise() {
        RestClient.Builder b = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        KindwiseClient noKey = new KindwiseClient("  ", b);

        assertThrows(IllegalStateException.class, noKey::remainingCredits);
        assertThrows(IllegalStateException.class, () -> noKey.healthAssessment(photo));
        server.verify(); // no requests were expected, and none were made
    }
}

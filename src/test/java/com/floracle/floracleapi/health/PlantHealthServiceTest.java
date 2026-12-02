package com.floracle.floracleapi.health;

import com.floracle.floracleapi.APIclients.KindwiseClient;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Kindwise is a Mockito fake here: no real calls, no credits spent. */
class PlantHealthServiceTest {

    private final KindwiseClient kindwise = mock(KindwiseClient.class);
    private final UserRepository users = mock(UserRepository.class);
    private final VesselRepository vessels = mock(VesselRepository.class);
    private final ZoneRepository zones = mock(ZoneRepository.class);
    private final MutableClock clock = new MutableClock();

    private static final int MAX = PlantHealthService.HEALTH_MAX_PER_USER_PER_DAY;

    private final UUID userId = UUID.randomUUID();
    private final UUID vesselId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();
    private final byte[] photo = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private static final String KINDWISE_JSON = """
            {"access_token":"tok123","status":"COMPLETED",
             "input":{"images":["https://plant.id/media/stored-copy.jpg"]},
             "result":{"is_healthy":{"binary":false,"probability":0.2},
                       "disease":{"suggestions":[{"name":"powdery mildew","probability":0.8}]}}}
            """;

    private PlantHealthService service(int reserve) {
        return new PlantHealthService(kindwise, users, vessels, zones, reserve,
                new DailyHealthCheckLimiter(PlantHealthService.HEALTH_MAX_PER_USER_PER_DAY, clock));
    }

    private final PlantHealthService service = service(PlantHealthService.HEALTH_CREDIT_RESERVE);

    @BeforeEach
    void userOwnsTheVessel() {
        when(users.existsById(userId)).thenReturn(true);
        when(vessels.findById(vesselId)).thenReturn(Optional.of(Vessel.builder().id(vesselId).zoneId(zoneId).build()));
        when(zones.findById(zoneId)).thenReturn(Optional.of(Zone.builder().id(zoneId).userId(userId).build()));
    }

    private void kindwiseAnswers(int status, String json) {
        JsonNode body = json == null ? null : new ObjectMapper().readTree(json);
        when(kindwise.healthAssessment(any())).thenReturn(new KindwiseClient.Response(status, body));
    }

    private HealthCheckException fails(PlantHealthService s) {
        return assertThrows(HealthCheckException.class, () -> s.check(userId, vesselId, photo));
    }

    // ── Happy path ──────────────────────────────────────────────────────────────

    @Test
    void ok_passesKindwiseJsonThroughAndDropsInput() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(200, KINDWISE_JSON);

        JsonNode out = service.check(userId, vesselId, photo);

        assertFalse(out.has("input"), "input links to Kindwise's stored photo and must be dropped");
        assertEquals("tok123", out.get("access_token").asString());
        assertEquals("COMPLETED", out.get("status").asString());
        JsonNode expectedResult = new ObjectMapper().readTree(KINDWISE_JSON).get("result");
        assertEquals(expectedResult, out.get("result"), "result must be passed through unchanged");
        verify(kindwise, times(1)).healthAssessment(photo);
    }

    // ── Credit protection ───────────────────────────────────────────────────────

    @Test
    void reserveReached_outOfCreditsAndNoPaidCall() {
        when(kindwise.remainingCredits()).thenReturn(PlantHealthService.HEALTH_CREDIT_RESERVE); // exactly at reserve

        HealthCheckException e = fails(service);

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertEquals("OUT_OF_CREDITS", e.getCode());
        verify(kindwise, never()).healthAssessment(any());
    }

    @Test
    void reserveOf1000_outOfCreditsWithoutCallingKindwise() {
        when(kindwise.remainingCredits()).thenReturn(500);

        HealthCheckException e = fails(service(1000));

        assertEquals("OUT_OF_CREDITS", e.getCode());
        verify(kindwise, never()).healthAssessment(any());
    }

    @Test
    void usageCallFails_502AndNoPaidCall() {
        when(kindwise.remainingCredits()).thenThrow(new ResourceAccessException("timed out"));

        HealthCheckException e = fails(service);

        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatus());
        assertEquals("HEALTH_SERVICE_UNAVAILABLE", e.getCode());
        verify(kindwise, never()).healthAssessment(any());
    }

    // ── Daily cap ───────────────────────────────────────────────────────────────

    @Test
    void oneOverTheDailyCap_limitReachedAndNoKindwiseCalls() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(200, KINDWISE_JSON);
        for (int i = 0; i < MAX; i++) service.check(userId, vesselId, photo);

        HealthCheckException e = fails(service);

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertEquals("LIMIT_REACHED", e.getCode());
        verify(kindwise, times(MAX)).healthAssessment(any());
        verify(kindwise, times(MAX)).remainingCredits(); // the extra call didn't even ask for the balance
    }

    @Test
    void failedCallsDoNotCountTowardTheCap() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(500, null);
        for (int i = 0; i < 7; i++) fails(service);

        kindwiseAnswers(200, KINDWISE_JSON);
        assertDoesNotThrow(() -> service.check(userId, vesselId, photo));
    }

    @Test
    void capResetsTheNextDay() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(200, KINDWISE_JSON);
        for (int i = 0; i < MAX; i++) service.check(userId, vesselId, photo);
        assertEquals("LIMIT_REACHED", fails(service).getCode());

        clock.plusDays(1);

        assertDoesNotThrow(() -> service.check(userId, vesselId, photo));
    }

    @Test
    void capIsPerUser() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(200, KINDWISE_JSON);
        for (int i = 0; i < MAX; i++) service.check(userId, vesselId, photo);

        UUID other = UUID.randomUUID();
        UUID otherVessel = UUID.randomUUID();
        UUID otherZone = UUID.randomUUID();
        when(users.existsById(other)).thenReturn(true);
        when(vessels.findById(otherVessel)).thenReturn(Optional.of(Vessel.builder().id(otherVessel).zoneId(otherZone).build()));
        when(zones.findById(otherZone)).thenReturn(Optional.of(Zone.builder().id(otherZone).userId(other).build()));

        assertDoesNotThrow(() -> service.check(other, otherVessel, photo));
    }

    // ── Kindwise error mapping, never retried ───────────────────────────────────

    @Test
    void kindwise429_outOfCredits() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(429, null);

        HealthCheckException e = fails(service);

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertEquals("OUT_OF_CREDITS", e.getCode());
        verify(kindwise, times(1)).healthAssessment(any());
    }

    @Test
    void kindwise400_badImage() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(400, null);

        HealthCheckException e = fails(service);

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("BAD_IMAGE", e.getCode());
        verify(kindwise, times(1)).healthAssessment(any());
    }

    @Test
    void kindwise500_unavailable() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(500, null);

        HealthCheckException e = fails(service);

        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatus());
        assertEquals("HEALTH_SERVICE_UNAVAILABLE", e.getCode());
        verify(kindwise, times(1)).healthAssessment(any());
    }

    @Test
    void kindwise401_unavailable() {
        when(kindwise.remainingCredits()).thenReturn(100);
        kindwiseAnswers(401, null);

        assertEquals("HEALTH_SERVICE_UNAVAILABLE", fails(service).getCode());
        verify(kindwise, times(1)).healthAssessment(any());
    }

    @Test
    void kindwiseTimeout_unavailable() {
        when(kindwise.remainingCredits()).thenReturn(100);
        when(kindwise.healthAssessment(any())).thenThrow(new ResourceAccessException("Read timed out"));

        HealthCheckException e = fails(service);

        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatus());
        assertEquals("HEALTH_SERVICE_UNAVAILABLE", e.getCode());
        verify(kindwise, times(1)).healthAssessment(any());
    }

    // ── Ownership, same as delete-vessel ────────────────────────────────────────

    @Test
    void someoneElsesVessel_notFoundAndNoKindwiseCalls() {
        when(zones.findById(zoneId)).thenReturn(Optional.of(Zone.builder().id(zoneId).userId(UUID.randomUUID()).build()));

        assertThrows(ResourceNotFound.class, () -> service.check(userId, vesselId, photo));
        verifyNoInteractions(kindwise);
    }

    @Test
    void missingVessel_notFound() {
        when(vessels.findById(vesselId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFound.class, () -> service.check(userId, vesselId, photo));
        verifyNoInteractions(kindwise);
    }

    @Test
    void unknownUser_notFound() {
        when(users.existsById(userId)).thenReturn(false);

        assertThrows(ResourceNotFound.class, () -> service.check(userId, vesselId, photo));
        verifyNoInteractions(kindwise);
    }

    /** A clock the test can move forward a day. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T15:00:00Z");

        void plusDays(int days) {
            now = now.plusSeconds(days * 86_400L);
        }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}

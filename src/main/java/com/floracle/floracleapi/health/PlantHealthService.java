package com.floracle.floracleapi.health;

import com.floracle.floracleapi.APIclients.KindwiseClient;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Clock;
import java.util.UUID;

import static com.floracle.floracleapi.health.HealthCheckException.*;

/**
 * Runs one plant health check through Kindwise, guarding our credits on the way.
 *
 * Order, each step stops early on a problem:
 *  1. The user exists and owns the vessel (same 404 as delete-vessel otherwise).
 *  2. The user has a slot left today (HEALTH_MAX_PER_USER_PER_DAY).
 *  3. Kindwise says we have more than HEALTH_CREDIT_RESERVE credits (free call).
 *  4. Only then: the paid health_assessment call, never retried.
 *
 * Logs exactly one line per call: userId, vesselId, outcome, credits left. Never the photo,
 * never the key, never Kindwise's error text.
 */
@Service
@Slf4j
public class PlantHealthService {

    /** Stop calling Kindwise when this many credits or fewer are left. */
    static final int HEALTH_CREDIT_RESERVE = 10;

    /** Successful health checks one user may run per day. Resets when the server restarts. */
    static final int HEALTH_MAX_PER_USER_PER_DAY = 95;

    private final KindwiseClient kindwise;
    private final UserRepository users;
    private final VesselRepository vessels;
    private final ZoneRepository zones;
    private final int creditReserve;
    private final DailyHealthCheckLimiter limiter;

    @Autowired
    public PlantHealthService(KindwiseClient kindwise, UserRepository users,
                              VesselRepository vessels, ZoneRepository zones) {
        this(kindwise, users, vessels, zones, HEALTH_CREDIT_RESERVE,
                new DailyHealthCheckLimiter(HEALTH_MAX_PER_USER_PER_DAY, Clock.systemDefaultZone()));
    }

    /** Lets tests choose the reserve and the clock. */
    PlantHealthService(KindwiseClient kindwise, UserRepository users, VesselRepository vessels,
                       ZoneRepository zones, int creditReserve, DailyHealthCheckLimiter limiter) {
        this.kindwise = kindwise;
        this.users = users;
        this.vessels = vessels;
        this.zones = zones;
        this.creditReserve = creditReserve;
        this.limiter = limiter;
    }

    /**
     * Returns Kindwise's JSON without the "input" object (it links to their stored copy of
     * the photo). Throws ResourceNotFound for a missing or someone else's vessel, and
     * HealthCheckException for everything else that goes wrong.
     */
    public JsonNode check(UUID userId, UUID vesselId, byte[] photo) {
        try {
            requireOwnedVessel(userId, vesselId);
        } catch (ResourceNotFound e) {
            log(userId, vesselId, "VESSEL_NOT_FOUND", null);
            throw e;
        }

        String outcome = "ERROR";
        Integer creditsLeft = null;
        boolean keepSlot = false;
        if (!limiter.tryAcquire(userId)) {
            log(userId, vesselId, LIMIT_REACHED, null);
            throw new HealthCheckException(HttpStatus.TOO_MANY_REQUESTS, LIMIT_REACHED);
        }
        try {
            try {
                creditsLeft = kindwise.remainingCredits();
            } catch (Exception e) {
                outcome = "USAGE_CHECK_FAILED";
                throw new HealthCheckException(HttpStatus.BAD_GATEWAY, HEALTH_SERVICE_UNAVAILABLE);
            }
            if (creditsLeft <= creditReserve) {
                outcome = OUT_OF_CREDITS + "_RESERVE";
                throw new HealthCheckException(HttpStatus.TOO_MANY_REQUESTS, OUT_OF_CREDITS);
            }

            KindwiseClient.Response res;
            try {
                res = kindwise.healthAssessment(photo);
            } catch (Exception e) { // timeout or connection failure
                outcome = "KINDWISE_UNREACHABLE";
                throw new HealthCheckException(HttpStatus.BAD_GATEWAY, HEALTH_SERVICE_UNAVAILABLE);
            }

            if (res.ok()) {
                keepSlot = true; // Kindwise accepted it and spent a credit: count it
                creditsLeft = creditsLeft - 1;
                if (res.body() == null || !res.body().isObject()) {
                    outcome = "KINDWISE_EMPTY_BODY";
                    throw new HealthCheckException(HttpStatus.BAD_GATEWAY, HEALTH_SERVICE_UNAVAILABLE);
                }
                ObjectNode body = (ObjectNode) res.body();
                body.remove("input");
                outcome = "OK";
                return body;
            }

            outcome = "KINDWISE_" + res.status();
            throw switch (res.status()) {
                case 429 -> new HealthCheckException(HttpStatus.TOO_MANY_REQUESTS, OUT_OF_CREDITS);
                case 400 -> new HealthCheckException(HttpStatus.BAD_REQUEST, BAD_IMAGE);
                default -> new HealthCheckException(HttpStatus.BAD_GATEWAY, HEALTH_SERVICE_UNAVAILABLE);
            };
        } finally {
            if (!keepSlot) limiter.release(userId);
            log(userId, vesselId, outcome, creditsLeft);
        }
    }

    /** Same check and same answer as delete-vessel: not found and not yours both look like 404. */
    private void requireOwnedVessel(UUID userId, UUID vesselId) {
        if (!users.existsById(userId)) throw new ResourceNotFound("Vessel not found");
        Vessel vessel = vessels.findById(vesselId)
                .orElseThrow(() -> new ResourceNotFound("Vessel not found"));
        UUID owner = vessel.getZoneId() == null ? null
                : zones.findById(vessel.getZoneId()).map(Zone::getUserId).orElse(null);
        if (owner == null || !owner.equals(userId)) {
            throw new ResourceNotFound("Vessel not found");
        }
    }

    private void log(UUID userId, UUID vesselId, String outcome, Integer creditsLeft) {
        log.info("health-check userId={} vesselId={} outcome={} creditsLeft={}",
                userId, vesselId, outcome, creditsLeft == null ? "unknown" : creditsLeft);
    }
}

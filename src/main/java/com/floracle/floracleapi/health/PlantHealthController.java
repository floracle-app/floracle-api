package com.floracle.floracleapi.health;

import com.floracle.floracleapi.exception.ResourceNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * POST /api/vessels/{vesselId}/health-check?userId=<uuid>
 * multipart/form-data with one field, "photo" (JPEG, PNG also accepted), at most 5MB.
 *
 * Who is calling works like the other endpoints: the app sends ?userId=, and a missing one
 * gets the same 400 as delete-vessel. A vessel that doesn't exist or isn't yours gets the
 * same empty 404 as delete-vessel.
 */
@RestController
@RequestMapping("/api/vessels")
public class PlantHealthController {

    /** Checked here, for this endpoint only. The global upload limit is left as it is. */
    static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;

    private final PlantHealthService health;

    public PlantHealthController(PlantHealthService health) {
        this.health = health;
    }

    @PostMapping("/{vesselId}/health-check")
    public ResponseEntity<?> healthCheck(@PathVariable UUID vesselId,
                                         @RequestParam UUID userId,
                                         @RequestParam(value = "photo", required = false) MultipartFile photo) {
        byte[] bytes = readImage(photo);
        if (bytes == null) return error(HttpStatus.BAD_REQUEST, HealthCheckException.BAD_IMAGE);
        try {
            return ResponseEntity.ok(health.check(userId, vesselId, bytes));
        } catch (ResourceNotFound e) {
            return ResponseEntity.notFound().build(); // same as delete-vessel
        } catch (HealthCheckException e) {
            return error(e.getStatus(), e.getCode());
        }
    }

    /** The photo's bytes, or null if it's missing, too big, or not really a JPEG/PNG. */
    private static byte[] readImage(MultipartFile photo) {
        if (photo == null || photo.isEmpty() || photo.getSize() > MAX_PHOTO_BYTES) return null;
        try {
            byte[] bytes = photo.getBytes();
            return isJpeg(bytes) || isPng(bytes) ? bytes : null;
        } catch (IOException e) {
            return null;
        }
    }

    // The first bytes of a file say what it really is, whatever its name or label claims.
    private static boolean isJpeg(byte[] b) {
        return b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b.length < sig.length) return false;
        for (int i = 0; i < sig.length; i++) if (b[i] != sig[i]) return false;
        return true;
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }
}

package com.floracle.floracleapi.health;

import com.floracle.floracleapi.controller.VesselController;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.service.VesselDataService;
import com.floracle.floracleapi.service.VesselDeletionService;
import com.floracle.floracleapi.service.VesselService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real Spring request handling, with the service faked. No Kindwise calls. */
class PlantHealthControllerTest {

    private final PlantHealthService health = mock(PlantHealthService.class);
    private final VesselDeletionService deletion = mock(VesselDeletionService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
            new PlantHealthController(health),
            new VesselController(mock(VesselService.class), mock(VesselDataService.class), deletion)
    ).build();

    private final UUID userId = UUID.randomUUID();
    private final UUID vesselId = UUID.randomUUID();
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0};

    private MockMultipartHttpServletRequestBuilder post(byte[] photo) {
        MockMultipartHttpServletRequestBuilder req = multipart("/api/vessels/{id}/health-check", vesselId);
        if (photo != null) req.file(new MockMultipartFile("photo", "plant.jpg", "image/jpeg", photo));
        return req;
    }

    @Test
    void ok_returnsTheServiceJson() throws Exception {
        when(health.check(userId, vesselId, JPEG)).thenReturn(
                new ObjectMapper().readTree("{\"status\":\"COMPLETED\",\"result\":{\"is_healthy\":{\"binary\":true}}}"));

        mvc.perform(post(JPEG).param("userId", userId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result.is_healthy.binary").value(true))
                .andExpect(jsonPath("$.input").doesNotExist());
    }

    @Test
    void pngIsAccepted() throws Exception {
        when(health.check(eq(userId), eq(vesselId), any())).thenReturn(new ObjectMapper().readTree("{}"));

        mvc.perform(post(PNG).param("userId", userId.toString())).andExpect(status().isOk());
    }

    // ── Missing login: same as delete-vessel ────────────────────────────────────

    @Test
    void missingUserId_sameResultAsDeleteVessel() throws Exception {
        MvcResult ours = mvc.perform(post(JPEG)).andReturn();
        MvcResult deleteVessel = mvc.perform(delete("/api/vessels/{id}", vesselId)).andReturn();

        assertEquals(HttpStatus.BAD_REQUEST.value(), ours.getResponse().getStatus());
        assertEquals(deleteVessel.getResponse().getStatus(), ours.getResponse().getStatus());
        assertEquals(deleteVessel.getResponse().getContentAsString(), ours.getResponse().getContentAsString());
        verifyNoInteractions(health);
    }

    // ── Not your vessel: same as delete-vessel ──────────────────────────────────

    @Test
    void notYourVessel_sameEmpty404AsDeleteVessel() throws Exception {
        when(health.check(eq(userId), eq(vesselId), any())).thenThrow(new ResourceNotFound("Vessel not found"));
        doThrow(new ResourceNotFound("Vessel not found")).when(deletion).delete(userId, vesselId);

        MvcResult ours = mvc.perform(post(JPEG).param("userId", userId.toString())).andReturn();
        MvcResult deleteVessel = mvc.perform(delete("/api/vessels/{id}", vesselId)
                .param("userId", userId.toString())).andReturn();

        assertEquals(404, ours.getResponse().getStatus());
        assertEquals(deleteVessel.getResponse().getStatus(), ours.getResponse().getStatus());
        assertEquals("", ours.getResponse().getContentAsString());
        assertEquals(deleteVessel.getResponse().getContentAsString(), ours.getResponse().getContentAsString());
    }

    // ── Bad images never reach the service (so never reach Kindwise) ────────────

    @Test
    void nonImage_badImage() throws Exception {
        byte[] text = "this is not a photo".getBytes();

        mvc.perform(post(text).param("userId", userId.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"error\":\"BAD_IMAGE\"}", true));
        verifyNoInteractions(health);
    }

    @Test
    void missingPhoto_badImage() throws Exception {
        mvc.perform(post(null).param("userId", userId.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"error\":\"BAD_IMAGE\"}", true));
        verifyNoInteractions(health);
    }

    @Test
    void emptyPhoto_badImage() throws Exception {
        mvc.perform(post(new byte[0]).param("userId", userId.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"error\":\"BAD_IMAGE\"}", true));
        verifyNoInteractions(health);
    }

    @Test
    void over5MB_badImage() throws Exception {
        byte[] big = new byte[(int) PlantHealthController.MAX_PHOTO_BYTES + 1];
        System.arraycopy(JPEG, 0, big, 0, JPEG.length);

        mvc.perform(post(big).param("userId", userId.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"error\":\"BAD_IMAGE\"}", true));
        verifyNoInteractions(health);
    }

    // ── Errors go out as {"error": CODE} and nothing else ───────────────────────

    @Test
    void serviceErrors_becomeJustTheErrorCode() throws Exception {
        Object[][] cases = {
                {HttpStatus.TOO_MANY_REQUESTS, "OUT_OF_CREDITS"},
                {HttpStatus.TOO_MANY_REQUESTS, "LIMIT_REACHED"},
                {HttpStatus.BAD_REQUEST, "BAD_IMAGE"},
                {HttpStatus.BAD_GATEWAY, "HEALTH_SERVICE_UNAVAILABLE"},
        };
        for (Object[] c : cases) {
            HttpStatus status = (HttpStatus) c[0];
            String code = (String) c[1];
            reset(health);
            when(health.check(eq(userId), eq(vesselId), any())).thenThrow(new HealthCheckException(status, code));

            mvc.perform(post(JPEG).param("userId", userId.toString()))
                    .andExpect(status().is(status.value()))
                    .andExpect(content().json("{\"error\":\"" + code + "\"}", true));
        }
    }
}

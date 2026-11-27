package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.MlPredictionClient;
import com.floracle.floracleapi.controller.MlOpsController;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MlOpsAndRetrainingTest {

    @Test
    void scheduledMonthlyRetrain_skipsWhenDisabled() {
        MlPredictionClient client = mock(MlPredictionClient.class);
        MlRetrainingJob job = new MlRetrainingJob(client, false, 35);

        job.scheduledMonthlyRetrain();

        verifyNoInteractions(client);
    }

    @Test
    void scheduledMonthlyRetrain_invokesClientWith35DayLookback() {
        MlPredictionClient client = mock(MlPredictionClient.class);
        when(client.triggerRetrain(false, 35, "spring_monthly_cron"))
                .thenReturn(Optional.of(Map.of("status", "PROMOTED", "hot_reloaded", true)));

        MlRetrainingJob job = new MlRetrainingJob(client, true, 35);
        job.scheduledMonthlyRetrain();

        verify(client).triggerRetrain(false, 35, "spring_monthly_cron");
    }

    @Test
    void controller_returns503WhenMlServiceOfflineOnRetrain() {
        MlPredictionClient client = mock(MlPredictionClient.class);
        when(client.triggerRetrain(true, null, "manual_api")).thenReturn(Optional.empty());

        MlRetrainingJob job = new MlRetrainingJob(client, true, 35);
        MlOpsController controller = new MlOpsController(client, job);

        ResponseEntity<Map<String, Object>> res = controller.retrainNow(true, null);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, res.getStatusCode());
        assertEquals("UNAVAILABLE", res.getBody().get("status"));
    }

    @Test
    void controller_returnsCombinedStatusWhenOnline() {
        MlPredictionClient client = mock(MlPredictionClient.class);
        when(client.getHealth()).thenReturn(Optional.of(Map.of("status", "UP", "sklearn_model_loaded", true)));
        when(client.getRetrainStatus()).thenReturn(Optional.of(Map.of(
                "current_model", Map.of("model_name", "ExtraTreesRegressor"),
                "monthly_retrain_due", false,
                "retraining_history", List.of()
        )));
        when(client.getDiseaseMetadata()).thenReturn(Optional.of(Map.of("trained_at", "2026-11-27")));

        MlRetrainingJob job = new MlRetrainingJob(client, true, 35);
        MlOpsController controller = new MlOpsController(client, job);

        ResponseEntity<Map<String, Object>> res = controller.getMlStatus();
        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals(true, res.getBody().get("mlServiceOnline"));
        assertNotNull(res.getBody().get("wateringModel"));
        assertNotNull(res.getBody().get("diseaseModels"));
    }
}

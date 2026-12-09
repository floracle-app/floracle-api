package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.MlPredictionClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * Automated monthly ML model retraining scheduler.
 * Runs once a month (default: 03:00 AM on the 1st of every month) via Spring's @EnableScheduling
 * to export newly accrued sensor telemetry, retrain the model with validation gates, and hot-reload.
 */
@Component
public class MlRetrainingJob {

    private static final Logger log = LoggerFactory.getLogger(MlRetrainingJob.class);

    private final MlPredictionClient mlClient;
    private final boolean autoRetrainEnabled;
    private final int monthlyLookbackDays;

    public MlRetrainingJob(
            MlPredictionClient mlClient,
            @Value("${floracle.ml.auto-retrain.enabled:true}") boolean autoRetrainEnabled,
            @Value("${floracle.ml.retrain-lookback-days:35}") int monthlyLookbackDays) {
        this.mlClient = mlClient;
        this.autoRetrainEnabled = autoRetrainEnabled;
        this.monthlyLookbackDays = monthlyLookbackDays;
    }

    /** Executes at 03:00 AM on the 1st day of every month after a new month of sensor data accrues. */
    @Scheduled(cron = "${floracle.ml.retrain-cron:0 0 3 1 * *}")
    public void scheduledMonthlyRetrain() {
        if (!autoRetrainEnabled) {
            log.info("Monthly ML retrain skipped (floracle.ml.auto-retrain.enabled=false).");
            return;
        }
        triggerRetrain(false, monthlyLookbackDays, "spring_monthly_cron");
    }

    public Optional<Map<String, Object>> triggerRetrain(boolean force, Integer lookbackDays, String source) {
        log.info("Starting ML model retraining (source={}, force={}, lookbackDays={})", source, force, lookbackDays);
        Optional<Map<String, Object>> result = mlClient.triggerRetrain(force, lookbackDays, source);
        result.ifPresentOrElse(
                res -> log.info("ML retrain finished: status={}, hot_reloaded={}",
                        res.get("status"), res.get("hot_reloaded")),
                () -> log.warn("ML retrain did not complete: ML service on port 8082 is unreachable")
        );
        return result;
    }
}

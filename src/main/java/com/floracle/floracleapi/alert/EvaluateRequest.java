package com.floracle.floracleapi.alert;

import java.util.List;
import java.util.UUID;


public record EvaluateRequest(UUID vesselId, PlantRanges ranges, List<ReadingSnapshot> readings) {
}


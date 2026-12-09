package com.floracle.floracleapi.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record WateringEventDto(UUID id, LocalDateTime wateredAt) {}

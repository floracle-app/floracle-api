package com.floracle.floracleapi.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.UUID;

/** Composite key for {@link VesselData}: one reading per vessel per timestamp. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class VesselDataId implements Serializable {
    private UUID vesselId;
    private LocalDateTime valTimestamp;
}

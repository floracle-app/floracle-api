package com.floracle.floracleapi.dto;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder

public class ZoneDto {
    private UUID id;
    private UUID userId;
    private String name;
    private List<VesselDto> vessels;

}

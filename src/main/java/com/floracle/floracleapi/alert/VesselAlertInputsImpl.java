package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.VesselSensorRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Feeds the alert check with real data: which vessels to check, each plant's ideal ranges,
 * and the latest sensor readings from vessel_data.
 *
 * The sensor currently sends only soil moisture and soil temperature, so lux and humidity are
 * null. The light and humidity alerts stay quiet until the hardware sends those values.
 */
@Component
public class VesselAlertInputsImpl implements VesselAlertInputs {

    private final VesselSensorRepository sensors;
    private final VesselRepository vessels;
    private final PlantRepository plants;
    private final RecentReadingRepository readings;

    public VesselAlertInputsImpl(VesselSensorRepository sensors,
                                 VesselRepository vessels,
                                 PlantRepository plants,
                                 RecentReadingRepository readings) {
        this.sensors = sensors;
        this.vessels = vessels;
        this.plants = plants;
        this.readings = readings;
    }

    /** Every vessel that has a sensor paired to it. */
    @Override
    @Transactional(readOnly = true)
    public List<UUID> activeVesselIds() {
        return sensors.findAll().stream()
                .map(VesselSensor::getVessel)
                .filter(Objects::nonNull)
                .map(Vessel::getId)
                .distinct()
                .toList();
    }

    /** The ideal ranges of the vessel's plant, or empty if no plant is set yet. */
    @Override
    @Transactional(readOnly = true)
    public Optional<PlantRanges> rangesFor(UUID vesselId) {
        return vessels.findById(vesselId)
                .map(Vessel::getPlantId)
                .flatMap(plants::findById)
                .map(p -> new PlantRanges(
                        d(p.getMoistureMin()), d(p.getMoistureMax()),
                        d(p.getLightMin()), d(p.getLightMax()),
                        d(p.getTempMin()), d(p.getTempMax()),
                        d(p.getHumidityMin()), d(p.getHumidityMax())));
    }

    /** Newest first, at most {@code count} readings. */
    @Override
    @Transactional(readOnly = true)
    public List<ReadingSnapshot> latestReadings(UUID vesselId, int count) {
        return readings.findByVesselIdOrderByValTimestampDesc(vesselId, PageRequest.of(0, count))
                .stream()
                .map(VesselAlertInputsImpl::toSnapshot)
                .toList();
    }

    /** There is no notification setting in the data model yet, so every vessel is checked. */
    @Override
    public boolean notificationsEnabled(UUID vesselId) {
        return true;
    }

    private static ReadingSnapshot toSnapshot(VesselData v) {
        return new ReadingSnapshot(
                // The API stamps readings with LocalDateTime.now(), i.e. server local time.
                v.getValTimestamp().atZone(ZoneId.systemDefault()).toInstant(),
                (double) v.getMoisturePercent(),
                null,                    // lux: not measured yet
                v.getSoilTemperature(),  // tempC
                null);                   // humidity: not measured yet
    }

    private static Double d(Integer value) {
        return value == null ? null : value.doubleValue();
    }
}
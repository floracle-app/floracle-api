package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.VesselSensorRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Optional;
import java.util.UUID;

/**
 * Feeds the alert check with real data: which vessels to check, each plant's ideal ranges,
 * the latest sensor readings, and whether the owner wants notifications.
 *
 * Moisture and soil temperature come from the vessel's own sensor (vessel_data). Light and
 * humidity come from the sensor of the zone the vessel is in (zone_data). A vessel in a zone
 * with no zone sensor simply has no light or humidity values, so those alerts stay quiet.
 */
@Component
public class VesselAlertInputsImpl implements VesselAlertInputs {

    /**
     * A room is dark at night, so a single lux reading says little. Light is judged by the
     * brightest zone reading in this window instead.
     */
    static final Duration LIGHT_WINDOW = Duration.ofHours(24);

    /** A zone humidity reading older than this (compared to the vessel reading) is not used. */
    static final Duration HUMIDITY_MAX_AGE = Duration.ofHours(3);

    private final VesselSensorRepository sensors;
    private final VesselRepository vessels;
    private final PlantRepository plants;
    private final RecentReadingRepository readings;
    private final ZoneRepository zones;
    private final UserRepository users;
    private final RecentZoneReadingRepository zoneReadings;

    public VesselAlertInputsImpl(VesselSensorRepository sensors,
                                 VesselRepository vessels,
                                 PlantRepository plants,
                                 RecentReadingRepository readings,
                                 ZoneRepository zones,
                                 UserRepository users,
                                 RecentZoneReadingRepository zoneReadings) {
        this.sensors = sensors;
        this.vessels = vessels;
        this.plants = plants;
        this.readings = readings;
        this.zones = zones;
        this.users = users;
        this.zoneReadings = zoneReadings;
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
                .map(Vessel::getPlant)
                .map(p -> new PlantRanges(
                        d(p.getMoistureMin()), d(p.getMoistureMax()),
                        d(p.getLightMin()), d(p.getLightMax()),
                        d(p.getTempMin()), d(p.getTempMax()),
                        d(p.getHumidityMin()), d(p.getHumidityMax())));
    }

    /** Newest first, at most {@code count} readings, with the zone's light and humidity added. */
    @Override
    @Transactional(readOnly = true)
    public List<ReadingSnapshot> latestReadings(UUID vesselId, int count) {
        List<VesselData> rows = readings.findByVesselIdOrderByValTimestampDesc(vesselId, PageRequest.of(0, count));
        if (rows.isEmpty()) {
            return List.of();
        }
        LocalDateTime oldest = rows.get(rows.size() - 1).getValTimestamp();
        List<ZoneData> zoneRows = zoneReadingsFor(vesselId, oldest);
        return rows.stream()
                .map(r -> toSnapshot(r, zoneRows))
                .toList();
    }

    /**
     * Follows vessel -> zone -> user and returns that user's notification setting.
     * If anything in the chain is missing, or the setting is empty, the default is on.
     */
    @Override
    @Transactional(readOnly = true)
    public boolean notificationsEnabled(UUID vesselId) {
        return vessels.findById(vesselId)
                .map(Vessel::getZone)
                .map(Zone::getUser)
                .map(User::getNotificationsEnabled)
                .orElse(true);
    }

    /** The vessel's zone readings reaching back far enough to cover the light window. Newest first. */
    private List<ZoneData> zoneReadingsFor(UUID vesselId, LocalDateTime oldestVesselReading) {
        return vessels.findById(vesselId)
                .map(Vessel::getZone)
                .map(Zone::getId)
                .map(zoneId -> zoneReadings
                        .findByZoneIdAndValTimestampGreaterThanEqualOrderByValTimestampDesc(
                                zoneId, oldestVesselReading.minus(LIGHT_WINDOW)))
                .orElse(List.of());
    }

    private static ReadingSnapshot toSnapshot(VesselData v, List<ZoneData> zoneRows) {
        LocalDateTime at = v.getValTimestamp();
        return new ReadingSnapshot(
                // The API stamps readings with LocalDateTime.now(), i.e. server local time.
                at.atZone(ZoneId.systemDefault()).toInstant(),
                (double) v.getMoisturePercent(),
                brightestLux(zoneRows, at),
                v.getSoilTemperature(),  // tempC
                humidityAt(zoneRows, at));
    }

    /** Brightest zone reading in the 24 hours up to {@code at}, or null if there are none. */
    private static Double brightestLux(List<ZoneData> zoneRows, LocalDateTime at) {
        LocalDateTime from = at.minus(LIGHT_WINDOW);
        OptionalDouble max = zoneRows.stream()
                .filter(z -> !z.getValTimestamp().isAfter(at) && z.getValTimestamp().isAfter(from))
                .mapToDouble(ZoneData::getLux)
                .max();
        return max.isPresent() ? Double.valueOf(max.getAsDouble()) : null;
    }

    /** Humidity from the newest zone reading at or before {@code at}, if it is recent enough. */
    private static Double humidityAt(List<ZoneData> zoneRows, LocalDateTime at) {
        return zoneRows.stream()
                .filter(z -> !z.getValTimestamp().isAfter(at))
                .filter(z -> Duration.between(z.getValTimestamp(), at).compareTo(HUMIDITY_MAX_AGE) <= 0)
                .findFirst()
                .map(ZoneData::getAmbientHumidity)
                .orElse(null);
    }

    private static Double d(Integer value) {
        return value == null ? null : value.doubleValue();
    }
}
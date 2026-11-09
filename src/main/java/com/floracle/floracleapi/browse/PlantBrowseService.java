package com.floracle.floracleapi.browse;

import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.repository.PlantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * Finds plants that suit a set of conditions. The plant table is small, so the plants are loaded
 * and filtered here, which keeps the rules easy to read and to test.
 */
@Service
public class PlantBrowseService {

    static final int MAX_RESULTS = 50;


    // "Forgiving" plants tolerate at least this wide a range. Set from the plant table's medians.
    static final int MIN_MOISTURE_SPREAD = 40; // median moisture_max - moisture_min
    static final int MIN_LIGHT_SPREAD = 0;     // TODO: set to the median of light_max - light_min
    private final PlantRepository plants;

    public PlantBrowseService(PlantRepository plants) {
        this.plants = plants;
    }

    /** Plants matching every condition that was given, sorted by common name. */
    @Transactional(readOnly = true)
    public List<Plant> browse(PlantBrowseFilter filter) {
        return plants.findAll().stream()
                .filter(p -> matches(p, filter))
                .sorted(Comparator.comparing(Plant::getCommonName,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .limit(MAX_RESULTS)
                .toList();
    }

    static boolean matches(Plant p, PlantBrowseFilter f) {
        if (!overlaps(p.getLightMin(), p.getLightMax(), f.lightMin(), f.lightMax())) {
            return false;
        }
        if (!overlaps(p.getTempMin(), p.getTempMax(), f.tempMin(), f.tempMax())) {
            return false;
        }
        if (Boolean.TRUE.equals(f.petSafe()) && !Boolean.FALSE.equals(p.getPoisonousToPets())) {
            return false; // poisonous, or unknown: not safe to promise
        }
        if (f.minWateringDays() != null
                && (p.getWateringBenchmarkDays() == null || p.getWateringBenchmarkDays() < f.minWateringDays())) {
            return false;
        }
        if (f.careLevel() != null && !f.careLevel().isBlank()
                && !f.careLevel().trim().equalsIgnoreCase(p.getCareLevel())) {
            return false;
        }
        if (f.maxMoistureMin() != null
                && (p.getMoistureMin() == null || p.getMoistureMin() > f.maxMoistureMin())) {
            return false;
        }
        if (Boolean.TRUE.equals(f.forgiving()) && !isForgiving(p)) {
            return false;
        }
        return true;
    }

    /** Wide tolerance for both light and moisture. A plant missing either range is not promised. */
    static boolean isForgiving(Plant p) {
        if (p.getLightMin() == null || p.getLightMax() == null
                || p.getMoistureMin() == null || p.getMoistureMax() == null) {
            return false;
        }
        return p.getLightMax() - p.getLightMin() >= MIN_LIGHT_SPREAD
                && p.getMoistureMax() - p.getMoistureMin() >= MIN_MOISTURE_SPREAD;
    }



    /**
     * True when the plant's range [plantMin, plantMax] overlaps the wanted range. Either wanted
     * bound can be missing (open ended). If nothing is wanted, everything matches; if something is
     * wanted but the plant has no range stored, it does not match.
     */
    private static boolean overlaps(Integer plantMin, Integer plantMax, Integer wantMin, Integer wantMax) {
        if (wantMin == null && wantMax == null) {
            return true;
        }
        if (plantMin == null || plantMax == null) {
            return false;
        }
        boolean startsBeforeWantedEnds = wantMax == null || plantMin <= wantMax;
        boolean endsAfterWantedStarts = wantMin == null || plantMax >= wantMin;
        return startsBeforeWantedEnds && endsAfterWantedStarts;
    }
}
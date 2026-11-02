package com.floracle.floracleapi.browse;

/**
 * What the user is looking for. Every field is optional: a field left empty does not filter.
 * Light and temperature are ranges in the same units as the plant table (min and max are both
 * optional, so "at least 2000" is just lightMin = 2000). maxMoistureMin keeps plants that are
 * happy with soil as dry as that percentage, i.e. whose own minimum moisture is at most this.
 */
public record PlantBrowseFilter(
        Integer lightMin,
        Integer lightMax,
        Integer tempMin,
        Integer tempMax,
        Boolean petSafe,
        Integer minWateringDays,
        String careLevel,
        Integer maxMoistureMin) {

    /** Same filter without the moisture condition. */
    public PlantBrowseFilter(Integer lightMin, Integer lightMax, Integer tempMin, Integer tempMax,
                             Boolean petSafe, Integer minWateringDays, String careLevel) {
        this(lightMin, lightMax, tempMin, tempMax, petSafe, minWateringDays, careLevel, null);
    }

    /** A filter that matches every plant. */
    public static PlantBrowseFilter none() {
        return new PlantBrowseFilter(null, null, null, null, null, null, null, null);
    }
}
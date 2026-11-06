package com.floracle.floracleapi.browse;

/**
 * What the user is looking for. Every field is optional: a field left empty does not filter.
 * Light and temperature are ranges in the same units as the plant table (min and max are both
 * optional, so "at least 2000" is just lightMin = 2000). maxMoistureMin keeps plants that are
 * happy with soil as dry as that percentage, i.e. whose own minimum moisture is at most this.
 * forgiving = true keeps only plants that tolerate a wide range of light and moisture.
 */
public record PlantBrowseFilter(
        Integer lightMin,
        Integer lightMax,
        Integer tempMin,
        Integer tempMax,
        Boolean petSafe,
        Integer minWateringDays,
        String careLevel,
        Integer maxMoistureMin,
        Boolean forgiving) {

    /** Same filter without the forgiving condition. */
    public PlantBrowseFilter(Integer lightMin, Integer lightMax, Integer tempMin, Integer tempMax,
                             Boolean petSafe, Integer minWateringDays, String careLevel,
                             Integer maxMoistureMin) {
        this(lightMin, lightMax, tempMin, tempMax, petSafe, minWateringDays, careLevel,
                maxMoistureMin, null);
    }

    /** Same filter without the moisture and forgiving conditions. */
    public PlantBrowseFilter(Integer lightMin, Integer lightMax, Integer tempMin, Integer tempMax,
                             Boolean petSafe, Integer minWateringDays, String careLevel) {
        this(lightMin, lightMax, tempMin, tempMax, petSafe, minWateringDays, careLevel, null, null);
    }

    /** A filter that matches every plant. */
    public static PlantBrowseFilter none() {
        return new PlantBrowseFilter(null, null, null, null, null, null, null, null, null);
    }
}
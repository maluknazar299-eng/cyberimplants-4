package com.friends.cyberimplants;

public enum Implant {
    EYE("cyber_eye"),
    LEGS("cyber_legs"),
    ARM("cyber_arm"),
    HEART("cyber_heart"),
    SANDEVISTAN("sandevistan"),
    MANTIS("mantis_blades"),
    GORILLA("gorilla_arms"),
    ARMOR("subdermal_armor"),
    CAMO("optical_camo"),
    TENDONS("reinforced_tendons"),
    LUNGS("cyber_lungs"),
    THERMAL("thermal_shield"),
    NEURAL("neural_processor"),
    BLOOD_PUMP("blood_pump");

    public final String id;
    public final String tag;

    Implant(String id) {
        this.id = id;
        this.tag = "cyberimplant_" + id;
    }
}

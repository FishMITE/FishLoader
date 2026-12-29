package org.moddedmite.fishloader.builtin.highway.api.dimensions;

/** Immutable visual state. -1 means use the host's clock or biome color. */
public record DimensionEnvironment(String skybox, float ambient, int skyColor, int fogColor, float sunAngle) {
    public static final DimensionEnvironment DEFAULT = new DimensionEnvironment("overworld", 0, -1, -1, -1);

    public DimensionEnvironment(boolean sky, float ambient, int skyColor, int fogColor, float sunAngle) {
        this(sky ? "overworld" : "none", ambient, skyColor, fogColor, sunAngle);
    }

    public boolean sky() { return skybox.equals("overworld"); }
    public boolean endSky() { return skybox.equals("end"); }

    public DimensionEnvironment {
        if (!skybox.equals("none") && !skybox.equals("overworld") && !skybox.equals("end"))
            throw new IllegalArgumentException("Invalid skybox " + skybox);
        if (!(ambient >= 0 && ambient <= 1)) throw new IllegalArgumentException("Invalid ambient_light");
        if (skyColor < -1 || skyColor > 0xffffff || fogColor < -1 || fogColor > 0xffffff)
            throw new IllegalArgumentException("Invalid environment color");
        if (sunAngle != -1 && !(sunAngle >= 0 && sunAngle < 360))
            throw new IllegalArgumentException("Invalid visual/sun_angle");
    }
}

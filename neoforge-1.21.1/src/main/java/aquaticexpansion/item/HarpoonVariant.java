package aquaticexpansion.item;

public enum HarpoonVariant {
    // The last column preserves the previous cone half-angle in radians for mob throws.
    BAMBOO("bamboo", 3, 3.0, 0.0299910048568779),
    FLINT("flint", 4, 2.25, 0.022496204277883902),
    SHARK_TOOTH("shark_tooth", 5, 0.25, 0.0024999947916861977),
    IRON("iron", 6, 1.25, 0.012499349019361679),
    SEA_PLATINUM("sea_platinum", 8, 0.8, 0.007999829339886634);

    private final String id;
    private final int damage;
    private final double maxSpreadRadians;
    private final double mobMaxSpreadRadians;

    HarpoonVariant(String id, int damage, double maxSpreadDegrees, double mobMaxSpreadRadians) {
        this.id = id;
        this.damage = damage;
        this.maxSpreadRadians = Math.toRadians(maxSpreadDegrees);
        this.mobMaxSpreadRadians = mobMaxSpreadRadians;
    }

    public String id() {
        return id;
    }

    public String itemId() {
        return id + "_harpoon";
    }

    public int damage() {
        return damage;
    }

    public double maxSpreadRadians() {
        return maxSpreadRadians;
    }

    public double mobMaxSpreadRadians() {
        return mobMaxSpreadRadians;
    }
}

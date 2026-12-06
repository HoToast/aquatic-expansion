package aquaticexpansion.item;

public enum FlintlockType {
    PISTOL("flintlock_pistol", 4, 7.0F, 2.75, 1),
    BLUNDERBUSS("blunderbuss", 8, 6.5F, 5.5, 2),
    BARNACLE("barnacle_flintlock", 4, 4.0F, 2.0, 0),
    RIFLE("flintlock_rifle", 1, 40.0F, 0.0, 1),
    SCOPED_RIFLE("spyglass_flintlock_rifle", 1, 40.0F, 0.0, 1),
    BAYONET_RIFLE("bayonet_flintlock_rifle", 1, 40.0F, 0.0, 1);

    private final String id;
    private final int pellets;
    private final float damage;
    private final double spreadCosine;
    private final int ammo;

    FlintlockType(String id, int pellets, float damage, double halfAngleDegrees, int ammo) {
        this.id = id;
        this.pellets = pellets;
        this.damage = damage;
        this.spreadCosine = Math.cos(Math.toRadians(halfAngleDegrees));
        this.ammo = ammo;
    }

    public String id() { return id; }
    public int pellets() { return pellets; }
    public float damage() { return damage; }
    public double spreadCosine() { return spreadCosine; }
    public int ammo() { return ammo; }
    public boolean rifle() { return this == RIFLE || this == SCOPED_RIFLE || this == BAYONET_RIFLE; }
}

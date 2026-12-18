package dev.yamiat.stigmas;

/** Side-effect-free balance rules shared by administration and runtime validation. */
public final class StigmaRules {
    public static final double SKYBOUND_DEFAULT_DRAIN = 0.25;

    private StigmaRules() {}

    public static double effectiveMultiplier(double global, double stigma) {
        return global * stigma;
    }

    public static double clampEnergy(double energy, double capacity) {
        return Double.isFinite(energy) ? Math.max(0, Math.min(energy, capacity)) : 0;
    }

    public static double tickEnergy(double energy, double capacity, boolean active, double drain, double regen) {
        return clampEnergy(energy + (active ? -drain : regen) / 20.0, capacity);
    }

    /** Distance projection factor: 1 for points inside the sphere; less for outside. */
    public static double radiusFactor(double distance, double radius) {
        return distance > radius ? radius / distance : 1;
    }
}

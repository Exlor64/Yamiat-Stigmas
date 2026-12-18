package dev.yamiat.stigmas;

/** Side-effect-free balance rules shared by administration and runtime validation. */
public final class StigmaRules {
    public static final double SKYBOUND_DEFAULT_DRAIN = 0.25;
    public static final double SKYBOUND_DEFAULT_COOLDOWN_SECONDS = 5.0;
    public static final double MAX_COOLDOWN_SECONDS = 300.0;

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

    /** Round up so a fractional setting is never shortened; standard server tick rate is 20 Hz. */
    public static long cooldownTicks(double seconds) {
        return Double.isFinite(seconds) ? (long)Math.ceil(Math.max(0, Math.min(seconds, MAX_COOLDOWN_SECONDS)) * 20.0) : 0;
    }

    /** Accepted health or absorption damage disrupts an active wisp; a canceled/immune hit does not. */
    public static boolean disruptsWisp(float healthDamage, float absorbedDamage) {
        return healthDamage > 0 || absorbedDamage > 0;
    }

    /** Distance projection factor: 1 for points inside the sphere; less for outside. */
    public static double radiusFactor(double distance, double radius) {
        return distance > radius ? radius / distance : 1;
    }
}

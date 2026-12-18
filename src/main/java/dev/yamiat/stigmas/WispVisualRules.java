package dev.yamiat.stigmas;

/** Shared visibility/lifetime rules for the exclusively client-rendered wisp effects. */
final class WispVisualRules {
    static final int TRAIL_LIFETIME = 12;
    static final double TRAIL_BREAK_DISTANCE_SQUARED = 9.0;
    private WispVisualRules() {}

    static boolean visible(boolean active, boolean cameraSubject, boolean firstPerson) {
        return active && !(cameraSubject && firstPerson);
    }

    static double sparkSize(double age) {
        return Math.max(0.0, Math.min(1.0, 1.0 - age / TRAIL_LIFETIME));
    }

    static boolean breaksTrail(double distanceSquared) {
        return distanceSquared > TRAIL_BREAK_DISTANCE_SQUARED;
    }
}

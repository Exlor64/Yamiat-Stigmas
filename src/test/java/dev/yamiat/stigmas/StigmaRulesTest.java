package dev.yamiat.stigmas;

/** JDK-only regression suite: runnable even without downloading Minecraft. */
public final class StigmaRulesTest {
    private static int assertions;
    public static void main(String[] args) {
        near(StigmaRules.effectiveMultiplier(1.5, 2), 3);
        near(24 * StigmaRules.effectiveMultiplier(1, 1), 24);
        near(StigmaRules.radiusFactor(30, 24) * 30, 24);
        near(StigmaRules.radiusFactor(12, 24), 1);
        near(StigmaRules.radiusFactor(0, 24), 1);
        near(StigmaRules.clampEnergy(120, 100), 100);
        near(StigmaRules.clampEnergy(-1, 100), 0);
        near(StigmaRules.clampEnergy(Double.NaN, 100), 0);
        double energy = 100;
        for (int i = 0; i < 400; i++) energy = StigmaRules.tickEnergy(energy, 100, true, 5, 2.5);
        near(energy, 0);
        for (int i = 0; i < 800; i++) energy = StigmaRules.tickEnergy(energy, 100, false, 5, 2.5);
        near(energy, 100);
        check(StigmaType.SKYBOUND_ARCHITECT.initialOwner.toString().equals("edf7c299-2047-4937-8d23-4e4ab193c357"));
        check(StigmaType.byId("skybound_architect") == StigmaType.SKYBOUND_ARCHITECT);
        System.out.println("Passed " + assertions + " Stigma rules checks.");
    }
    private static void near(double a, double b) { check(Math.abs(a - b) < 1.0e-9); }
    private static void check(boolean condition) {
        assertions++;
        if (!condition) throw new AssertionError("Check " + assertions + " failed");
    }
}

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
        TestStigmaSessions tests = new TestStigmaSessions();
        var player = java.util.UUID.randomUUID();
        var other = java.util.UUID.randomUUID();
        StigmaType skybound = StigmaType.SKYBOUND_ARCHITECT;
        check(tests.effectiveType(player, null) == null);
        check(tests.effectiveType(player, skybound) == skybound);
        tests.grant(player, skybound, 100);
        check(tests.effectiveType(player, null) == skybound);
        near(tests.get(player).energy(), 100);
        tests.get(player).setEnergy(32, 100);
        tests.grant(other, skybound, 80);
        near(tests.get(player).energy(), 32);
        near(tests.get(other).energy(), 80);
        tests.get(other).setEnergy(1000, 80);
        near(tests.get(other).energy(), 80);
        check(tests.clear(player));
        check(tests.get(player) == null);
        check(tests.effectiveType(player, skybound) == skybound);
        check(tests.effectiveType(player, null) == null);
        check(!tests.clear(player));
        check(tests.get(other) != null);
        tests.clearAll();
        check(tests.get(other) == null);
        near(StigmaRules.SKYBOUND_DEFAULT_DRAIN, 0.25);
        double flight = 100;
        for (int i = 0; i < 7999; i++) flight = StigmaRules.tickEnergy(flight, 100, true, StigmaRules.SKYBOUND_DEFAULT_DRAIN, 2.5);
        near(flight, 0.0125);
        near(StigmaRules.tickEnergy(flight, 100, true, StigmaRules.SKYBOUND_DEFAULT_DRAIN, 2.5), 0);
        architectChecks();
        wispVisualChecks();
        surfaceChecks();
        cooldownChecks();
        System.out.println("Passed " + assertions + " Stigma rules checks.");
    }
    private static void cooldownChecks() {
        near(StigmaRules.SKYBOUND_DEFAULT_COOLDOWN_SECONDS, 5);
        check(StigmaRules.cooldownTicks(StigmaRules.SKYBOUND_DEFAULT_COOLDOWN_SECONDS) == 100);
        check(StigmaRules.cooldownTicks(0) == 0);
        check(StigmaRules.cooldownTicks(.01) == 1);
        check(StigmaRules.cooldownTicks(5.01) == 101);
        check(StigmaRules.cooldownTicks(-5) == 0);
        check(StigmaRules.cooldownTicks(Double.NaN) == 0);
        check(StigmaRules.cooldownTicks(10000) == 6000);
        check(StigmaRules.disruptsWisp(1, 0));
        check(StigmaRules.disruptsWisp(0, 2));
        check(!StigmaRules.disruptsWisp(0, 0));
        var cooldowns = new StigmaCooldowns();
        var player = java.util.UUID.randomUUID();
        var other = java.util.UUID.randomUUID();
        var type = StigmaType.SKYBOUND_ARCHITECT;
        check(cooldowns.remaining(player, type, 1000) == 0);
        cooldowns.start(player, type, 1000, 5);
        check(cooldowns.remaining(player, type, 1000) == 100);
        check(cooldowns.remaining(player, type, 1001) == 99);
        check(cooldowns.remaining(player, type, 1099) == 1);
        check(cooldowns.remaining(other, type, 1001) == 0);
        // Rechecking doesn't extend the deadline; immediate reactivation is allowed at tick 100.
        check(cooldowns.remaining(player, type, 1100) == 0);
        cooldowns.start(player, type, 1200, 0);
        check(cooldowns.remaining(player, type, 1200) == 0);
        cooldowns.start(player, type, 1300, 5);
        cooldowns.start(player, type, 1305, 1);
        check(cooldowns.remaining(player, type, 1305) == 95);
        cooldowns.prune(1400);
        check(cooldowns.remaining(player, type, 1400) == 0);
        cooldowns.start(other, type, 1500, 5);
        cooldowns.clear();
        check(cooldowns.remaining(other, type, 1500) == 0);
    }
    private static void surfaceChecks() {
        var floor = new ArchitectSurfaceStroke.FaceCell(new ArchitectStroke.Cell(0, 1, 0), 1, 1);
        // Solid floor at y=0 and a wall at x=3; the painted floor/wall shares its corner cell.
        var wall = new ArchitectSurfaceStroke.FaceCell(new ArchitectStroke.Cell(2, 4, 0), 0, -1);
        java.util.function.Predicate<ArchitectSurfaceStroke.FaceCell> supported = face ->
            face.support().y() == 0 || face.support().x() == 3;
        var surface = new ArchitectSurfaceStroke(floor, 100);
        check(surface.append(wall, supported));
        var flat = surface.plan(1, 32, 100);
        check(flat.valid() && flat.placements().size() == 6);
        check(flat.placements().contains(floor));
        check(flat.placements().contains(wall));
        check(flat.placements().stream().anyMatch(p -> p.cell().equals(new ArchitectStroke.Cell(2, 2, 0))));
        var extruded = surface.plan(2, 32, 100);
        check(extruded.valid());
        check(extruded.placements().stream().anyMatch(p -> p.cell().equals(new ArchitectStroke.Cell(0, 2, 0)) && p.axis() == 1));
        check(extruded.placements().stream().anyMatch(p -> p.cell().equals(new ArchitectStroke.Cell(1, 4, 0)) && p.axis() == 0 && p.sign() == -1));
        check(extruded.placements().stream().map(ArchitectSurfaceStroke.FaceCell::cell).distinct().count() == extruded.placements().size());
        check(extruded.placements().size() == 10);
        check(!surface.plan(2, 32, 9).valid());
        check(!surface.plan(33, 32, 100).valid());
        check(!surface.append(new ArchitectSurfaceStroke.FaceCell(new ArchitectStroke.Cell(7, 8, 0), 1, 1), supported));
        var limited = new ArchitectSurfaceStroke(floor, 3);
        check(!limited.append(wall, supported));
        check(limited.last().equals(floor) && limited.plan(1, 32, 100).placements().size() == 1);
        var separated = new ArchitectSurfaceStroke(floor, 100);
        var elevated = new ArchitectSurfaceStroke.FaceCell(new ArchitectStroke.Cell(0, 6, 0), 1, 1);
        check(separated.append(elevated, p -> true));
        check(separated.plan(1, 32, 100).placements().size() == 2);
        var gap = new ArchitectSurfaceStroke(floor, 100);
        check(gap.append(floor.at(new ArchitectStroke.Cell(4, 1, 0)), p -> p.cell().x() != 2));
        check(gap.plan(1, 32, 100).placements().size() == 4);
    }
    private static void wispVisualChecks() {
        check(!WispVisualRules.visible(false, false, false));
        check(!WispVisualRules.visible(true, true, true));
        check(WispVisualRules.visible(true, true, false));
        check(WispVisualRules.visible(true, false, true));
        check(WispVisualRules.visible(true, false, false));
        near(WispVisualRules.sparkSize(0), 1);
        near(WispVisualRules.sparkSize(6), .5);
        near(WispVisualRules.sparkSize(12), 0);
        near(WispVisualRules.sparkSize(15), 0);
        check(!WispVisualRules.breaksTrail(1));
        check(WispVisualRules.breaksTrail(16));
    }
    private static void architectChecks() {
        var start = new ArchitectStroke.Cell(0, 10, 0);
        var stroke = new ArchitectStroke(start, 1, 1024);
        check(stroke.append(new ArchitectStroke.Cell(2, 10, 0), c -> true));
        check(stroke.size() == 3);
        check(stroke.append(new ArchitectStroke.Cell(2, 10, 2), c -> true));
        check(stroke.size() == 5);
        check(stroke.append(new ArchitectStroke.Cell(2, 10, 0), c -> true));
        check(stroke.size() == 5);
        check(stroke.append(new ArchitectStroke.Cell(2, 10, 2), c -> true));
        check(!stroke.append(new ArchitectStroke.Cell(2, 11, 2), c -> true));
        check(!stroke.append(new ArchitectStroke.Cell(Integer.MAX_VALUE, 10, 2), c -> true));
        var free = ArchitectShapes.plan(stroke, start, 1, 1, 3, 32, 1024, ArchitectShapes.Mode.FREEHAND);
        check(free.valid() && free.cells().size() == 15);
        check(free.cells().contains(new ArchitectStroke.Cell(2, 12, 2)));
        check(!free.cells().contains(new ArchitectStroke.Cell(1, 11, 1)));
        var line = ArchitectShapes.plan(stroke, start, 1, -1, 2, 32, 1024, ArchitectShapes.Mode.LINE);
        check(line.valid() && line.cells().size() == 6);
        check(line.cells().contains(new ArchitectStroke.Cell(1, 9, 1)));
        var square = ArchitectShapes.plan(stroke, start, 1, 1, 3, 32, 1024, ArchitectShapes.Mode.SQUARE);
        check(square.valid() && square.cells().size() == 27);
        var cube = ArchitectShapes.plan(stroke, start, 1, 1, 3, 32, 1024, ArchitectShapes.Mode.CUBE);
        check(cube.valid() && cube.cells().size() == 26);
        check(!cube.cells().contains(new ArchitectStroke.Cell(1, 11, 1)));
        var big = new ArchitectStroke(start, 1, 1024);
        big.append(new ArchitectStroke.Cell(4, 10, 4), c -> true);
        var circle = ArchitectShapes.plan(big, start, 1, 1, 2, 32, 1024, ArchitectShapes.Mode.CIRCLE);
        check(circle.valid() && circle.cells().size() == 42);
        var sphere = ArchitectShapes.plan(big, start, 1, 1, 5, 32, 1024, ArchitectShapes.Mode.SPHERE);
        check(sphere.valid() && sphere.cells().size() < 125);
        check(!sphere.cells().contains(new ArchitectStroke.Cell(2, 12, 2)));
        check(sphere.cells().contains(new ArchitectStroke.Cell(2, 14, 2)));
        var pyramid = ArchitectShapes.plan(big, start, 1, 1, 5, 32, 1024, ArchitectShapes.Mode.PYRAMID);
        check(pyramid.valid() && pyramid.cells().contains(new ArchitectStroke.Cell(2, 14, 2)));
        check(!pyramid.cells().contains(new ArchitectStroke.Cell(2, 11, 2)));
        var wall = new ArchitectStroke(new ArchitectStroke.Cell(12, 0, 0), 0, 1024);
        wall.append(new ArchitectStroke.Cell(12, 2, 2), c -> true);
        var wallCube = ArchitectShapes.plan(wall, new ArchitectStroke.Cell(12, 0, 0), 0, -1, 3, 32, 1024, ArchitectShapes.Mode.CUBE);
        check(wallCube.valid() && wallCube.cells().size() == 26);
        check(wallCube.cells().contains(new ArchitectStroke.Cell(10, 2, 2)));
        check(!wallCube.cells().contains(new ArchitectStroke.Cell(11, 1, 1)));
        check(!ArchitectShapes.plan(stroke, start, 1, 1, 10, 32, 10, ArchitectShapes.Mode.SQUARE).valid());
        check(!ArchitectShapes.plan(stroke, start, 1, 1, 33, 32, 1024, ArchitectShapes.Mode.CUBE).valid());
        check(ArchitectShapes.Mode.FREEHAND.step(-1) == ArchitectShapes.Mode.PYRAMID);
        check(ArchitectShapes.Mode.byId(99) == null);
        near(0.1 * 100, 10);
        check(ArchitectStroke.firstReserveSlot(36, 0, i -> i == 0 || i == 12) == 12);
        check(ArchitectStroke.firstReserveSlot(36, 4, i -> i == 4) == -1);
        check(ArchitectStroke.firstReserveSlot(36, 0, i -> i == 18 || i == 5) == 5);
        check(ArchitectStroke.firstReserveSlot(36, 4, i -> false) == -1);
    }
    private static void near(double a, double b) { check(Math.abs(a - b) < 1.0e-9); }
    private static void check(boolean condition) {
        assertions++;
        if (!condition) throw new AssertionError("Check " + assertions + " failed");
    }
}

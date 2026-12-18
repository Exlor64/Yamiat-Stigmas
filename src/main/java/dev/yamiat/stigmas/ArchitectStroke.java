package dev.yamiat.stigmas;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

/** A freehand, ordered, duplicate-free footprint on one fixed Cartesian plane. */
final class ArchitectStroke {
    record Cell(int x, int y, int z) {
        int axis(int axis) { return axis == 0 ? x : axis == 1 ? y : z; }
        Cell extrude(int axis, int sign, int layer) {
            int offset = sign * layer;
            return new Cell(x + (axis == 0 ? offset : 0), y + (axis == 1 ? offset : 0), z + (axis == 2 ? offset : 0));
        }
    }

    private final int axis;
    private final int plane;
    private final int limit;
    private final LinkedHashSet<Cell> cells = new LinkedHashSet<>();
    private Cell last;

    ArchitectStroke(Cell start, int axis, int limit) {
        this.axis = axis;
        this.plane = start.axis(axis);
        this.limit = limit;
        cells.add(start);
        last = start;
    }

    int size() { return cells.size(); }
    Set<Cell> cells() { return java.util.Collections.unmodifiableSet(cells); }
    Cell last() { return last; }
    long volume(int layers) { return (long) size() * layers; }

    /** Interpolate between samples, avoiding gaps when the cursor moves quickly. */
    boolean append(Cell next, Predicate<Cell> allowed) {
        if (next.axis(axis) != plane || !allowed.test(next)) return false;
        long dx = (long) next.x() - last.x();
        long dy = (long) next.y() - last.y();
        long dz = (long) next.z() - last.z();
        long distance = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        if (distance > 256) return false; // Bounded work even for malformed network input.
        if (distance == 0) return true;
        Cell from = last;
        for (int i = 1; i <= distance; i++) {
            double t = (double) i / distance;
            Cell cell = new Cell((int) Math.round(from.x() + dx * t), (int) Math.round(from.y() + dy * t), (int) Math.round(from.z() + dz * t));
            if (!allowed.test(cell)) return false;
            if (cells.size() >= limit && !cells.contains(cell)) return false;
            cells.add(cell);
            last = cell;
        }
        return true;
    }

    static int firstReserveSlot(int slots, int selected, java.util.function.IntPredicate matches) {
        for (int i = 0; i < slots; i++) if (i != selected && matches.test(i)) return i;
        return -1;
    }
}

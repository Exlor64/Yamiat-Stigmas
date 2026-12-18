package dev.yamiat.stigmas;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Freehand samples carry their own outward face, allowing a single stroke to turn corners. */
final class ArchitectSurfaceStroke {
    record FaceCell(ArchitectStroke.Cell cell, int axis, int sign) {
        FaceCell {
            if (axis < 0 || axis > 2 || Math.abs(sign) != 1) throw new IllegalArgumentException("Invalid face");
        }
        FaceCell at(ArchitectStroke.Cell position) { return new FaceCell(position, axis, sign); }
        FaceCell extrude(int layer) { return at(cell.extrude(axis, sign, layer)); }
        ArchitectStroke.Cell support() { return cell.extrude(axis, -sign, 1); }
    }

    record Plan(List<FaceCell> placements, boolean valid) {
        static Plan planar(ArchitectShapes.Plan plan, int axis, int sign) {
            return new Plan(plan.cells().stream().map(c -> new FaceCell(c, axis, sign)).toList(), plan.valid());
        }
    }

    private final Set<FaceCell> faces = new LinkedHashSet<>();
    private final Set<ArchitectStroke.Cell> cells = new LinkedHashSet<>();
    private final int limit;
    private FaceCell last;

    ArchitectSurfaceStroke(FaceCell start, int limit) {
        this.limit = limit;
        add(start);
        last = start;
    }

    FaceCell last() { return last; }

    private boolean add(FaceCell face) {
        if (cells.size() >= limit && !cells.contains(face.cell())) return false;
        cells.add(face.cell());
        faces.add(face);
        return true;
    }

    /**
     * Interpolate on real surfaces only. At a perpendicular corner, route through the intersection
     * of the two face planes; a cell at the seam can carry both normals. Parallel separated faces
     * do not create an arbitrary bridge through the air.
     */
    boolean append(FaceCell next, Predicate<FaceCell> allowed) {
        if (!allowed.test(next)) return false;
        FaceCell from = last;
        if (from.equals(next)) return true;
        long dx = (long)next.cell().x() - from.cell().x();
        long dy = (long)next.cell().y() - from.cell().y();
        long dz = (long)next.cell().z() - from.cell().z();
        if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) > 256) return false;
        var additions = new LinkedHashSet<FaceCell>();
        if (from.axis() == next.axis()) {
            if (from.sign() == next.sign() && from.cell().axis(from.axis()) == next.cell().axis(next.axis())) {
                segment(from, next, allowed, additions);
            } else additions.add(next);
        } else {
            ArchitectStroke.Cell corner = withAxis(next.cell(), from.axis(), from.cell().axis(from.axis()));
            segment(from, from.at(corner), allowed, additions);
            FaceCell nextCorner = next.at(corner);
            if (allowed.test(nextCorner)) additions.add(nextCorner);
            segment(nextCorner, next, allowed, additions);
        }
        // Validate the entire sample before mutating; preview and server cannot accumulate
        // different partial segments just because the footprint cap was reached.
        additions.add(next);
        long extra = additions.stream().map(FaceCell::cell).distinct().filter(c -> !cells.contains(c)).count();
        if (cells.size() + extra > limit) return false;
        for (FaceCell sample : additions) add(sample);
        last = next;
        return true;
    }

    private void segment(FaceCell from, FaceCell to, Predicate<FaceCell> allowed, Set<FaceCell> additions) {
        long dx = (long)to.cell().x() - from.cell().x();
        long dy = (long)to.cell().y() - from.cell().y();
        long dz = (long)to.cell().z() - from.cell().z();
        long distance = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        for (int i = 1; i <= distance; i++) {
            double t = (double)i / distance;
            FaceCell sample = from.at(new ArchitectStroke.Cell((int)Math.round(from.cell().x() + dx*t),
                (int)Math.round(from.cell().y() + dy*t), (int)Math.round(from.cell().z() + dz*t)));
            // Missing support or reach gaps are never filled in by interpolation.
            if (allowed.test(sample)) additions.add(sample);
        }
    }

    private static ArchitectStroke.Cell withAxis(ArchitectStroke.Cell cell, int axis, int value) {
        return switch (axis) {
            case 0 -> new ArchitectStroke.Cell(value, cell.y(), cell.z());
            case 1 -> new ArchitectStroke.Cell(cell.x(), value, cell.z());
            default -> new ArchitectStroke.Cell(cell.x(), cell.y(), value);
        };
    }

    Plan plan(int depth, int maxDepth, int cap) {
        var unique = new LinkedHashMap<ArchitectStroke.Cell, FaceCell>();
        if (depth < 1 || depth > maxDepth || depth > 128 || cap < 1) return new Plan(List.of(), false);
        // Put the original footprint first, then grow it outward. Overlapping extrusions at
        // corners consume one block and one energy charge, not one per contributing face.
        for (int layer = 0; layer < depth; layer++) {
            for (FaceCell face : faces) {
                FaceCell placement = face.extrude(layer);
                if (unique.containsKey(placement.cell())) continue;
                if (unique.size() >= cap) return new Plan(new ArrayList<>(unique.values()), false);
                unique.put(placement.cell(), placement);
            }
        }
        return new Plan(new ArrayList<>(unique.values()), !unique.isEmpty());
    }
}

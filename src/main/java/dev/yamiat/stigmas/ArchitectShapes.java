package dev.yamiat.stigmas;

import java.util.ArrayList;
import java.util.List;

/** Generates bounded voxel plans from the fixed face of a drawing. Never touches game state. */
final class ArchitectShapes {
    enum Mode {
        FREEHAND("Freehand"), LINE("Line"), SQUARE("Filled square"), CIRCLE("Filled circle"),
        CUBE("Hollow cube"), SPHERE("Hollow sphere"), PYRAMID("Hollow pyramid");
        final String label;
        Mode(String label) { this.label = label; }
        static Mode byId(int id) { return id >= 0 && id < values().length ? values()[id] : null; }
        Mode step(int direction) { return values()[Math.floorMod(ordinal() + direction, values().length)]; }
    }
    record Plan(List<ArchitectStroke.Cell> cells, boolean valid) {}

    private ArchitectShapes() {}

    static Plan plan(ArchitectStroke stroke, ArchitectStroke.Cell start, int axis, int sign, int depth, int maxDepth, int limit, Mode mode) {
        List<ArchitectStroke.Cell> out = new ArrayList<>();
        if (depth < 1 || depth > maxDepth || limit < 1 || mode == null) return new Plan(out, false);
        if (mode == Mode.FREEHAND || mode == Mode.LINE) {
            ArchitectStroke line = stroke;
            if (mode == Mode.LINE) {
                line = new ArchitectStroke(start, axis, limit);
                if (!line.append(stroke.last(), c -> true)) return new Plan(out, false);
            }
            for (int layer = 0; layer < depth; layer++) {
                for (var c : line.cells()) {
                    if (out.size() == limit) return new Plan(out, false);
                    out.add(c.extrude(axis, sign, layer));
                }
            }
            return new Plan(out, true);
        }

        int uAxis = axis == 0 ? 1 : 0;
        int vAxis = axis == 2 ? 1 : 2;
        int du = stroke.last().axis(uAxis) - start.axis(uAxis);
        int dv = stroke.last().axis(vAxis) - start.axis(vAxis);
        int side = Math.max(Math.abs(du), Math.abs(dv)) + 1;
        // Independent hard bound prevents unbounded voxel scans with malicious packets.
        if (side < 1 || side > 128 || depth > 128) return new Plan(out, false);
        int uSign = du < 0 ? -1 : 1, vSign = dv < 0 ? -1 : 1;

        for (int layer = 0; layer < depth; layer++) {
            for (int u = 0; u < side; u++) {
                for (int v = 0; v < side; v++) {
                    if (!included(mode, side, depth, u, v, layer)) continue;
                    if (out.size() == limit) return new Plan(out, false);
                    ArchitectStroke.Cell cell = start.extrude(uAxis, uSign, u).extrude(vAxis, vSign, v).extrude(axis, sign, layer);
                    out.add(cell);
                }
            }
        }
        return new Plan(out, !out.isEmpty());
    }

    private static boolean included(Mode mode, int side, int depth, int u, int v, int layer) {
        return switch (mode) {
            case SQUARE -> true;
            case CIRCLE -> ellipse(u, v, side);
            case CUBE -> layer == 0 || layer == depth - 1 || u == 0 || v == 0 || u == side - 1 || v == side - 1;
            case SPHERE -> ellipsoid(u, v, layer, side, depth) &&
                (!ellipsoid(u - 1, v, layer, side, depth) || !ellipsoid(u + 1, v, layer, side, depth)
                || !ellipsoid(u, v - 1, layer, side, depth) || !ellipsoid(u, v + 1, layer, side, depth)
                || !ellipsoid(u, v, layer - 1, side, depth) || !ellipsoid(u, v, layer + 1, side, depth));
            case PYRAMID -> pyramid(u, v, layer, side, depth) &&
                (layer == 0 || !pyramid(u, v, layer + 1, side, depth)
                || !pyramid(u - 1, v, layer, side, depth) || !pyramid(u + 1, v, layer, side, depth)
                || !pyramid(u, v - 1, layer, side, depth) || !pyramid(u, v + 1, layer, side, depth));
            default -> false;
        };
    }
    private static boolean ellipse(int u, int v, int side) {
        double center = (side - 1) / 2.0, r = side / 2.0;
        return (u - center) * (u - center) + (v - center) * (v - center) <= r * r;
    }
    private static boolean ellipsoid(int u, int v, int layer, int side, int depth) {
        if (u < 0 || v < 0 || layer < 0 || u >= side || v >= side || layer >= depth) return false;
        double center = (side - 1) / 2.0, r = side / 2.0, h = depth / 2.0;
        double a = (u - center) / r, b = (v - center) / r, c = (layer - (depth - 1) / 2.0) / h;
        return a*a + b*b + c*c <= 1.0;
    }
    private static boolean pyramid(int u, int v, int layer, int side, int depth) {
        if (layer < 0 || layer >= depth) return false;
        int inset = depth == 1 ? 0 : (int) Math.floor((side - 1) * (double) layer / (2 * (depth - 1)));
        return u >= inset && v >= inset && u < side - inset && v < side - inset;
    }
}

package dev.yamiat.stigmas;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

final class ArchitectGeometry {
    private ArchitectGeometry() {}
    static int axis(Direction face) {
        return switch (face.getAxis()) { case X -> 0; case Y -> 1; case Z -> 2; };
    }
    static int sign(Direction face) { return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : -1; }
    static ArchitectStroke.Cell cell(BlockPos p) { return new ArchitectStroke.Cell(p.getX(), p.getY(), p.getZ()); }
    static BlockPos pos(ArchitectStroke.Cell c) { return new BlockPos(c.x(), c.y(), c.z()); }
    static BlockPos extrude(ArchitectStroke.Cell c, Direction face, int layer) {
        return pos(c.extrude(axis(face), sign(face), layer));
    }
    static boolean within(Vec3 eye, BlockPos pos, double range) {
        return eye.distanceToSqr(Vec3.atCenterOf(pos)) <= range * range + 1.0e-6;
    }

    /** Intersect the camera ray with the original clicked face, not the terrain behind it. */
    static BlockPos project(Vec3 eye, Vec3 look, BlockPos start, Direction face, double reach) {
        int axis = axis(face);
        double plane = cell(start).axis(axis) + (sign(face) < 0 ? 1 : 0);
        double origin = component(eye, axis), direction = component(look, axis);
        if (Math.abs(direction) < 1.0e-7) return null;
        double distance = (plane - origin) / direction;
        if (!Double.isFinite(distance) || distance < 0 || distance > reach + 1) return null;
        BlockPos p = BlockPos.containing(eye.add(look.scale(distance)));
        BlockPos projected = switch (axis) {
            case 0 -> new BlockPos(start.getX(), p.getY(), p.getZ());
            case 1 -> new BlockPos(p.getX(), start.getY(), p.getZ());
            default -> new BlockPos(p.getX(), p.getY(), start.getZ());
        };
        return within(eye, projected, reach) ? projected : null;
    }
    private static double component(Vec3 vec, int axis) { return axis == 0 ? vec.x : axis == 1 ? vec.y : vec.z; }
}

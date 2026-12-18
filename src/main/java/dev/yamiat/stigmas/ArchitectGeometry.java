package dev.yamiat.stigmas;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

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
    static ArchitectSurfaceStroke.FaceCell surface(BlockPos p, Direction face) {
        return new ArchitectSurfaceStroke.FaceCell(cell(p), axis(face), sign(face));
    }
    static ArchitectSurfaceStroke.FaceCell surface(BlockHitResult hit) {
        return surface(hit.getBlockPos().relative(hit.getDirection()), hit.getDirection());
    }
    static Direction face(ArchitectSurfaceStroke.FaceCell cell) {
        return Direction.fromAxisAndDirection(switch (cell.axis()) {
            case 0 -> Direction.Axis.X;
            case 1 -> Direction.Axis.Y;
            default -> Direction.Axis.Z;
        }, cell.sign() > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }
    static boolean surfaceAllowed(Level level, Vec3 eye, ArchitectSurfaceStroke.FaceCell sample, double reach) {
        BlockPos target = pos(sample.cell()), support = pos(sample.support());
        return within(eye, target, reach) && level.hasChunkAt(target) && level.hasChunkAt(support)
            && !level.isOutsideBuildHeight(target) && level.getWorldBorder().isWithinBounds(target)
            && !level.getBlockState(support).isAir();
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

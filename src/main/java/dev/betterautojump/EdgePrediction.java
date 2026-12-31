package dev.betterautojump;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class EdgePrediction {
    private static final double FOOT_DEPTH = 1.0E-4;

    private EdgePrediction() {}

    static boolean leavesSupport(LocalPlayer player, Input input) {
        Level level = player.level();
        AABB body = player.getBoundingBox();
        // Let the last supported step finish. Vanilla can still report onGround
        // after horizontal motion has cleared the lip (Y is resolved first).
        if (hasSupport(player, body)) {
            if (needsShorterStride(player, input, body)) input.forwardImpulse = 0.82F;
            return false;
        }

        Vec3 motion = predictedMotion(player, input);
        if (motion.horizontalDistanceSqr() < 1.0E-7) return false;

        // Clip against walls before testing the new footprint, including diagonal slides.
        Vec3 travel = Entity.collideBoundingBox(player, motion, body, level,
                level.getEntityCollisions(player, body.expandTowards(motion)));
        if (travel.horizontalDistanceSqr() < 1.0E-7) return false;
        // Skip a narrow seam or a turn back onto the platform.
        return !hasSupport(player, body.move(travel));
    }

    private static boolean needsShorterStride(LocalPlayer player, Input input, AABB body) {
        if (input.forwardImpulse != 1 || input.leftImpulse != 0) return false;
        Direction facing = player.getDirection();
        int x = facing.getStepX(), z = facing.getStepZ();
        Vec3 velocity = player.getDeltaMovement();
        double speed = velocity.x * x + velocity.z * z;
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double forward = -Mth.sin(yaw) * x + Mth.cos(yaw) * z;
        if (forward >= 0.9986 && speed >= -0.003 && speed < 0.152
                && Math.abs(velocity.x * z - velocity.z * x) <= 0.009
                && singleBlockStart(player, body, facing, Math.max(0, speed), forward)) return true;
        if (forward < 0.99995 || Math.abs(speed - 0.15322) > 0.002
                || Math.abs(velocity.x * z - velocity.z * x) > 0.002) return false;

        // Measure along the run from the trailing edge of the player's feet.
        double rear = player.getX() * x + player.getZ() * z - 0.3;
        double normal = rear, eased = rear, slower = speed;
        for (int step = 1; step <= 9; step++) {
            double stride = speed + 0.1274 * forward;
            double shortStride = slower + 0.1274 * forward * (step == 1 ? 0.82 : 1);
            normal += stride;
            eased += shortStride;
            speed = stride * 0.546;
            slower = shortStride * 0.546;
        }
        int edge = Mth.floor(normal);
        double target = edge + 4.0;
        if (eased > edge - 0.003 || normal + 0.6 + jumpReach(speed, forward) >= target) return false;
        double tenth = slower + 0.1274 * forward;
        eased += tenth;
        if (eased <= edge || eased + 0.6 + jumpReach(tenth * 0.546, forward) < target + 0.008) return false;

        return clearCourse(player, body, facing, edge, target + 0.2 - rear, false);
    }

    private static boolean singleBlockStart(LocalPlayer player, AABB body, Direction facing,
                                            double speed, double forward) {
        int x = facing.getStepX(), z = facing.getStepZ();
        // At the back lip the centre may be over air. Locate the block by the leading toe.
        double front = player.getX() * x + player.getZ() * z + 0.3;
        int edge = Mth.floor(front) + 1;
        double remaining = edge - front + 0.6;
        if (remaining < 0.9 || landingMargin(remaining, speed, forward, 0) >= 0) return false;
        // Apply only this tick. If another reduced step is needed, recheck next tick.
        if (landingMargin(remaining, speed, forward, 1) < 0.008
                && landingMargin(remaining, speed, forward, 2) < 0.008) return false;
        return clearCourse(player, body, facing, edge, remaining + 4.2, true);
    }

    private static double landingMargin(double remaining, double speed, double forward, int reduced) {
        for (int tick = 0; tick < 10; tick++) {
            double step = speed + 0.1274 * forward * (tick < reduced ? 0.82 : 1);
            speed = step * 0.546;
            if (step >= remaining) {
                if (reduced > 0 && remaining < 0.003) return Double.NEGATIVE_INFINITY;
                return step - remaining + 0.6 + jumpReach(speed, forward) - 4;
            }
            remaining -= step;
        }
        return Double.NEGATIVE_INFINITY;
    }

    private static boolean clearCourse(LocalPlayer player, AABB body, Direction facing,
                                       int edge, double distance, boolean isolated) {
        int x = facing.getStepX(), z = facing.getStepZ();
        double lane = player.getX() * z + player.getZ() * x;
        if (Math.abs(lane - Mth.floor(lane) - 0.5) > (isolated ? 0.3 : 0.12) || body.minY != Math.floor(body.minY)
                || Math.abs(body.getXsize() - 0.6) > 1.0E-5 || !player.getActiveEffects().isEmpty()
                || Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.13) > 1.0E-5
                || Math.abs(player.getAttributeValue(Attributes.JUMP_STRENGTH) - 0.42) > 1.0E-5
                || Math.abs(player.getAttributeValue(Attributes.GRAVITY) - 0.08) > 1.0E-5) return false;

        Level level = player.level();
        BlockPos lip = BlockPos.containing((edge - 0.5) * x + lane * z, body.minY - 1,
                (edge - 0.5) * z + lane * x);
        if (isolated && !level.getBlockState(lip.relative(facing, -1)).isAir()) return false;
        for (int i = isolated ? 0 : -2; i <= 5; i++) {
            BlockPos pos = lip.relative(facing, i);
            BlockState state = level.getBlockState(pos);
            if (i > 0 && i < 5) {
                if (!state.isAir()) return false;
            } else if (!state.isCollisionShapeFullBlock(level, pos)
                    || state.getFriction(level, pos, player) != 0.6F
                    || state.getBlock().getSpeedFactor() != 1 || state.getBlock().getJumpFactor() != 1) return false;
        }
        // Allow for lateral drift during the approach and flight at up to 3 degrees.
        double side = isolated ? 0.36 : 0.08;
        AABB path = body.expandTowards(x * distance, 1.3, z * distance)
                .inflate(x == 0 ? side : 0.08, 0, z == 0 ? side : 0.08);
        return !level.getBlockCollisions(player, path).iterator().hasNext()
                && level.getEntityCollisions(player, path.expandTowards(0, -FOOT_DEPTH, 0)).isEmpty();
    }

    private static double jumpReach(double speed, double forward) {
        // Tick 12 resolves landing vertically before moving horizontally.
        double distance = speed + (0.1274 + 0.2) * forward;
        speed = distance * 0.546;
        for (int tick = 2; tick <= 11; tick++) {
            double stride = speed + 0.02548 * forward;
            distance += stride;
            speed = stride * 0.91;
        }
        return distance;
    }

    private static boolean hasSupport(LocalPlayer player, AABB box) {
        AABB sole = new AABB(box.minX, box.minY - FOOT_DEPTH, box.minZ,
                box.maxX, box.minY, box.maxZ);
        // The level intersects the actual voxel shapes, not their enclosing block boxes.
        return player.level().getCollisions(player, sole).iterator().hasNext();
    }

    private static Vec3 predictedMotion(LocalPlayer player, Input input) {
        Level level = player.level();
        BlockPos floor = player.getBlockPosBelowThatAffectsMyMovement();
        float friction = level.getBlockState(floor).getFriction(level, floor, player);
        float speed = (float) player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        float acceleration = speed * (0.21600002F / (friction * friction * friction));

        // LivingEntity damps input before moveRelative normalizes diagonal movement.
        Vec3 local = new Vec3(input.leftImpulse * 0.98F, 0, input.forwardImpulse * 0.98F);
        if (local.lengthSqr() > 1) local = local.normalize();
        local = local.scale(acceleration);
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        Vec3 velocity = player.getDeltaMovement();
        double dx = Math.abs(velocity.x) < 0.003 ? 0 : velocity.x;
        double dz = Math.abs(velocity.z) < 0.003 ? 0 : velocity.z;
        return new Vec3(dx + local.x * cos - local.z * sin, 0,
                dz + local.z * cos + local.x * sin);
    }
}

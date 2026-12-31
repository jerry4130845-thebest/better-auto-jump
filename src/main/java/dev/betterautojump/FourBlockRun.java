package dev.betterautojump;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// X/Z in a basis aligned to the course: distance along the lane and lateral offset.
record FourBlockRun(int x, int z, double remaining, double offset, double forward, double side,
                    double speed, double drift) {
    private static final float[] INPUTS = {1F, 0.94F, 0.88F, 0.82F};
    private static final double MAX_BOOST = 0.045;
    private static final double MAX_SPEED = 0.40;
    private static final double BOOST_REACH = 1 + 0.546 * (1 - Math.pow(0.91, 10)) / 0.09;

    static void adjustInput(LocalPlayer player, Input input) {
        FourBlockRun run = locate(player, input, false);
        if (run == null || run.margin(1, 1, 0, false) >= 0) return;
        // Prefer landing margin; ties keep the shorter, gentler input sequence.
        double best = 0.008;
        float selected = 1;
        for (int length = 1; length <= 4; length++) {
            for (float first : INPUTS) {
                if (first == 1) continue;
                for (float rest : INPUTS) {
                    if (length == 1 && rest != 1) continue;
                    double margin = run.margin(first, rest, length, false);
                    if (margin > best) {
                        best = margin;
                        selected = first;
                    }
                }
            }
        }
        input.forwardImpulse = selected;
    }

    static void assist(LocalPlayer player, Input input) {
        FourBlockRun run = locate(player, input, true);
        if (run == null) return;
        double margin = run.margin(1, 1, 0, true);
        if (!(margin < 0)) return;
        double boost = (0.02 - margin) / BOOST_REACH;
        if (boost > MAX_BOOST) return;
        Vec3 result = player.getDeltaMovement().add(run.x * boost, 0, run.z * boost);
        if (result.horizontalDistanceSqr() <= MAX_SPEED * MAX_SPEED) player.setDeltaMovement(result);
    }

    private double margin(float first, float rest, int length, boolean jumping) {
        double distance = -remaining, lane = offset, v = speed, w = drift;
        if (!jumping) {
            for (int tick = 0; distance < 0 && tick < 14; tick++) {
                if (length > 0 && distance > -0.003) return Double.NEGATIVE_INFINITY;
                double acceleration = 0.1274 * (tick == 0 ? first : tick < length ? rest : 1);
                v = damp(v) + acceleration * forward;
                w = damp(w) + acceleration * side;
                distance += v;
                lane += w;
                if (Math.abs(lane) > 0.48) return Double.NEGATIVE_INFINITY;
                v *= 0.546;
                w *= 0.546;
            }
            if (distance < 0) return Double.NEGATIVE_INFINITY;
            // The real LivingJumpEvent already includes this sprint impulse.
            v = damp(v) + 0.2 * forward;
            w = damp(w) + 0.2 * side;
        }
        // Landing Y is resolved before tick 12's horizontal movement.
        for (int tick = 1; tick <= 11; tick++) {
            double acceleration = tick == 1 ? 0.1274 : 0.02548;
            v = (tick == 1 ? v : damp(v)) + acceleration * forward;
            w = (tick == 1 ? w : damp(w)) + acceleration * side;
            distance += v;
            lane += w;
            v *= tick == 1 ? 0.546 : 0.91;
            w *= tick == 1 ? 0.546 : 0.91;
        }
        return Math.abs(lane) <= 0.72 ? distance + 0.6 - 4 : Double.NEGATIVE_INFINITY;
    }

    private static double damp(double v) {
        return Math.abs(v) < 0.003 ? 0 : v;
    }

    private static FourBlockRun locate(LocalPlayer player, Input input, boolean jumping) {
        AABB body = player.getBoundingBox();
        if (input.forwardImpulse != 1 || input.leftImpulse != 0 || body.minY != Math.floor(body.minY)
                || Math.abs(body.getXsize() - 0.6) > 1.0E-5 || !player.getActiveEffects().isEmpty()) return null;
        Direction facing = player.getDirection();
        int x = facing.getStepX(), z = facing.getStepZ();
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double forward = -Mth.sin(yaw) * x + Mth.cos(yaw) * z;
        double side = -Mth.sin(yaw) * z - Mth.cos(yaw) * x;
        Vec3 velocity = player.getDeltaMovement();
        double speed = velocity.x * x + velocity.z * z, drift = velocity.x * z - velocity.z * x;
        double rear = player.getX() * x + player.getZ() * z - 0.3;
        double lane = player.getX() * z - player.getZ() * x;
        double offset = lane - Mth.floor(lane) - 0.5;
        if (forward < 0.9986 || Math.abs(offset) > 0.35 || Math.abs(drift) > 0.024
                || speed < (jumping ? 0.20 : -0.003) || speed > (jumping ? MAX_SPEED : 0.16)) return null;
        Level level = player.level();
        // At jump time the heel is already over air. Look one cell back, not under the centre.
        int start = Mth.floor(rear) - (jumping ? 1 : 0);
        BlockPos pos = BlockPos.containing((start + 0.5) * x + lane * z, body.minY - 1,
                (start + 0.5) * z - lane * x);
        if (jumping && (Math.abs(velocity.y - 0.42) > 1.0E-5 || rear - start > 1.29)) return null;
        if (!jumping && level.getBlockState(pos).isAir()) {
            pos = pos.relative(facing); // toes on an isolated platform, heels over air
            start++;
            if (start >= rear + 0.6) return null;
        }
        int edge = start;
        while (edge - start < 4 && ordinary(player, pos)) {
            pos = pos.relative(facing);
            edge++;
        }
        double remaining = edge - rear;
        if (edge == start || (jumping ? remaining > 0 || remaining < -0.29 : remaining <= 0 || remaining > 3)) return null;
        for (int i = 0; i < 4; i++, pos = pos.relative(facing)) {
            if (!level.getBlockState(pos).isAir()) return null;
        }
        if (!ordinary(player, pos) || Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - 0.13) > 1.0E-5
                || Math.abs(player.getAttributeValue(Attributes.JUMP_STRENGTH) - 0.42) > 1.0E-5
                || Math.abs(player.getAttributeValue(Attributes.GRAVITY) - 0.08) > 1.0E-5) return null;
        // Reject a bridge or protruding support intruding into the four empty cells.
        AABB gap = body.move(x * remaining, 0, z * remaining).expandTowards(3.4 * x, 0, 3.4 * z);
        AABB sole = new AABB(gap.minX + 0.0001, body.minY - 0.0001, gap.minZ + 0.0001,
                gap.maxX - 0.0001, body.minY, gap.maxZ - 0.0001);
        if (level.getBlockCollisions(player, sole).iterator().hasNext()) return null;
        double distance = remaining + 4.2;
        AABB path = body.expandTowards(x * distance, 1.3, z * distance)
                .inflate(x == 0 ? 0.45 : 0, 0, z == 0 ? 0.45 : 0);
        if (level.getBlockCollisions(player, path).iterator().hasNext()
                || !level.getEntityCollisions(player, path.expandTowards(0, -0.0001, 0)).isEmpty()) return null;
        return new FourBlockRun(x, z, remaining, offset, forward, side, speed, drift);
    }

    private static boolean ordinary(LocalPlayer player, BlockPos pos) {
        Level level = player.level();
        BlockState state = level.getBlockState(pos);
        return state.isCollisionShapeFullBlock(level, pos) && state.getFriction(level, pos, player) == 0.6F
                && state.getBlock().getSpeedFactor() == 1 && state.getBlock().getJumpFactor() == 1;
    }
}

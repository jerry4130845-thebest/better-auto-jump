package dev.betterautojump;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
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
        if (hasSupport(player, body)) return false;

        Vec3 motion = predictedMotion(player, input);
        if (motion.horizontalDistanceSqr() < 1.0E-7) return false;

        // Clip against walls before testing the new footprint, including diagonal slides.
        Vec3 travel = Entity.collideBoundingBox(player, motion, body, level,
                level.getEntityCollisions(player, body.expandTowards(motion)));
        if (travel.horizontalDistanceSqr() < 1.0E-7) return false;
        // Skip a narrow seam or a turn back onto the platform.
        return !hasSupport(player, body.move(travel));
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

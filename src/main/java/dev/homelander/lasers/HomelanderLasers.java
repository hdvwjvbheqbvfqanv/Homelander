package dev.homelander.lasers;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class HomelanderLasers implements ModInitializer {
    public static final String MOD_ID = "homelander_lasers";
    private static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
    private static final double RANGE = 150.0;
    private static final double HALF_WIDTH = 0.0625; // 2 pixels at 16 px per block
    private static final float DAMAGE = 5.0F; // 2.5 hearts
    private static final int DAMAGE_INTERVAL = 10; // 0.5 sec at 20 TPS

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(ToggleLaserPayload.TYPE, ToggleLaserPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ToggleLaserPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                UUID id = player.getUUID();
                if (!ACTIVE.add(id)) ACTIVE.remove(id);
            });
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long tick = server.getTickCount();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!ACTIVE.contains(player.getUUID())) continue;
                if (!player.isAlive() || player.isSpectator()) {
                    ACTIVE.remove(player.getUUID());
                    continue;
                }
                fire(player, tick);
            }
        });
    }

    private static void fire(ServerPlayer player, long tick) {
       ServerLevel level = player.level();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 eye = player.getEyePosition();
        Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
        if (right.lengthSqr() < 0.001) right = new Vec3(1, 0, 0);

        // Three parallel samples per eye create a narrow 2-pixel-wide beam.
        for (double eyeOffset : new double[]{-0.085, 0.085}) {
            for (double widthOffset : new double[]{-HALF_WIDTH, 0, HALF_WIDTH}) {
                Vec3 origin = eye.add(right.scale(eyeOffset + widthOffset));
                Vec3 end = origin.add(look.scale(RANGE));
                BlockHitResult blockHit = level.clip(new ClipContext(
                        origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                double maxDistance = blockHit.getType() == HitResult.Type.MISS
                        ? RANGE : origin.distanceTo(blockHit.getLocation());
                damageEntities(player, level, origin, look, maxDistance, tick);
                if (blockHit.getType() == HitResult.Type.BLOCK) {
                    affectBlock(level, blockHit, player);
                }
            }
        }
    }

    private static void damageEntities(ServerPlayer player, ServerLevel level,
                                       Vec3 origin, Vec3 direction, double maxDistance, long tick) {
        if (tick % DAMAGE_INTERVAL != 0) return;
        Vec3 end = origin.add(direction.scale(maxDistance));
        AABB search = new AABB(origin, end).inflate(0.18);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != player && e.isAlive())) {
            AABB hitBox = target.getBoundingBox().inflate(0.08);
            if (hitBox.clip(origin, end).isPresent()) {
                target.hurtServer(level, player.damageSources().playerAttack(player), DAMAGE);
            }
        }
    }

    private static void affectBlock(ServerLevel level, BlockHitResult hit, ServerPlayer player) {
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0) return;

        float hardness = state.getDestroySpeed(level, pos);
        // Weak/ordinary blocks are vaporized; hard blocks are scorched and ignite nearby.
        if (hardness <= 3.0F && !state.is(Blocks.BEDROCK)) {
            level.destroyBlock(pos, true, player);
        } else {
            BlockPos firePos = pos.relative(hit.getDirection());
            if (level.getBlockState(firePos).isAir() && Blocks.FIRE.defaultBlockState()
                    .canSurvive(level, firePos)) {
                level.setBlockAndUpdate(firePos, Blocks.FIRE.defaultBlockState());
            }
            level.levelEvent(2004, pos, 0); // impact particles
        }
    }

    public static boolean isActive(UUID player) {
        return ACTIVE.contains(player);
    }
}

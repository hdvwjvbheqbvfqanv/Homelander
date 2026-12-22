package dev.homelander.lasers;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

public class HomelanderLasersClient implements ClientModInitializer {
    private static KeyMapping toggleKey;
    private static boolean locallyActive = false;
    private static int particleTimer = 0;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.homelander_lasers.toggle",
                GLFW.GLFW_KEY_L,
                KeyMapping.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                locallyActive = !locallyActive;
                if (client.getConnection() != null) {
                    ClientPlayNetworking.send(new ToggleLaserPayload());
                }
            }
            if (!locallyActive || client.player == null || client.level == null) return;

            // Lightweight red-hot visual trace while the authoritative server handles hits.
            if (++particleTimer % 2 == 0) {
                var player = client.player;
                var look = player.getLookAngle().normalize();
                var right = new net.minecraft.world.phys.Vec3(-look.z, 0, look.x).normalize();
                if (right.lengthSqr() < 0.001) right = new net.minecraft.world.phys.Vec3(1, 0, 0);
                var eye = player.getEyePosition();
                for (double side : new double[]{-0.085, 0.085}) {
                    for (int i = 1; i <= 30; i++) {
                        var p = eye.add(right.scale(side)).add(look.scale(i * 5.0));
                        if (client.level.getBlockState(net.minecraft.core.BlockPos.containing(p)).isAir()) {
                            client.level.addParticle(ParticleTypes.FLAME,
                                    p.x, p.y, p.z, 0, 0, 0);
                        }
                    }
                }
            }
        });
    }
}

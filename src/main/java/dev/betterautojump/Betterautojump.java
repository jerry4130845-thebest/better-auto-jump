package dev.betterautojump;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@Mod(value = Betterautojump.MODID, dist = Dist.CLIENT)
public class Betterautojump {
    public static final String MODID = "betterautojump";
    private final KeyMapping toggle = new KeyMapping(
            "key.betterautojump.toggle", GLFW.GLFW_KEY_G, "key.categories.movement");
    private boolean enabled;

    public Betterautojump(IEventBus modEventBus) {
        modEventBus.addListener(this::registerKeys);
        NeoForge.EVENT_BUS.addListener(this::handleToggle);
        NeoForge.EVENT_BUS.addListener(this::updateInput);
    }

    private void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(toggle);
    }

    private void handleToggle(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        while (toggle.consumeClick()) {
            if (client.player == null || client.screen != null) continue;
            enabled = !enabled;
            client.player.displayClientMessage(Component.translatable(enabled
                    ? "message.betterautojump.enabled" : "message.betterautojump.disabled"), true);
        }
    }

    private void updateInput(MovementInputUpdateEvent event) {
        if (!enabled) return;
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        Input input = event.getInput();
        if (player == null || player != event.getEntity() || client.screen != null
                || input.forwardImpulse <= 0 || player.isUsingItem()
                || input.jumping || input.shiftKeyDown || player.isShiftKeyDown()
                || !player.isAlive() || !player.onGround() || !player.isSprinting()
                || player.isPassenger() || player.isSpectator() || player.getAbilities().flying
                || player.isFallFlying() || player.isSwimming() || player.isInWater()
                || player.isInLava() || player.onClimbable()) return;

        if (EdgePrediction.leavesSupport(player, input)) input.jumping = true;
    }
}

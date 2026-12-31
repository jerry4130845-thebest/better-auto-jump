package dev.betterautojump;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent;
import org.lwjgl.glfw.GLFW;

@Mod(value = Betterautojump.MODID, dist = Dist.CLIENT)
public class Betterautojump {
    public static final String MODID = "betterautojump";
    private final KeyMapping toggle = new KeyMapping(
            "key.betterautojump.toggle", GLFW.GLFW_KEY_G, "key.categories.movement");
    private final KeyMapping mode = new KeyMapping(
            "key.betterautojump.mode", GLFW.GLFW_KEY_H, "key.categories.movement");
    private boolean enabled, aggressive;
    private record Request(LocalPlayer player, Level level, int tick, Input input) {}
    private Request pending;
    private boolean consumed;

    public Betterautojump(IEventBus modEventBus) {
        modEventBus.addListener(this::registerKeys);
        NeoForge.EVENT_BUS.addListener(this::handleToggle);
        NeoForge.EVENT_BUS.addListener(this::updateInput);
        NeoForge.EVENT_BUS.addListener(this::onJump);
    }

    private void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(toggle);
        event.register(mode);
    }

    private void handleToggle(ClientTickEvent.Post event) {
        pending = null;
        consumed = false;
        Minecraft client = Minecraft.getInstance();
        while (toggle.consumeClick()) {
            if (client.player == null || client.screen != null) continue;
            enabled = !enabled;
            showStatus(client.player);
        }
        while (mode.consumeClick()) {
            if (client.player == null || client.screen != null) continue;
            aggressive = !aggressive;
            showStatus(client.player);
        }
    }

    private void showStatus(LocalPlayer player) {
        var name = Component.translatable(aggressive ? "mode.betterautojump.aggressive"
                : "mode.betterautojump.vanilla").withStyle(aggressive ? ChatFormatting.GOLD : ChatFormatting.AQUA);
        player.displayClientMessage(Component.translatable(enabled ? "message.betterautojump.enabled"
                : "message.betterautojump.disabled", name).withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED), true);
    }

    private void updateInput(MovementInputUpdateEvent event) {
        if (!enabled) return;
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        Input input = event.getInput();
        if (player == null || player != event.getEntity()) return;
        pending = null;
        if (client.screen != null
                || input.forwardImpulse <= 0 || player.isUsingItem()
                || input.jumping || input.shiftKeyDown || player.isShiftKeyDown()
                || !player.isAlive() || !player.onGround() || !player.isSprinting()
                || player.isPassenger() || player.isSpectator() || player.getAbilities().flying
                || player.isFallFlying() || player.isSwimming() || player.isInWater()
                || player.isInLava() || player.onClimbable()) return;

        if (!EdgePrediction.leavesSupport(player, input, aggressive)) return;
        input.jumping = true;
        if (aggressive && !consumed) pending = new Request(player, player.level(), player.tickCount, input);
    }

    private void onJump(LivingJumpEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || pending == null || pending.player != player) return;
        Request request = pending;
        pending = null;
        consumed = true;
        Minecraft client = Minecraft.getInstance();
        if (!enabled || !aggressive || player != client.player || client.screen != null
                || request.level != player.level() || request.level != client.level || request.tick != player.tickCount
                || request.input != player.input || !request.input.jumping || client.options.keyJump.isDown()
                || !player.isSprinting() || player.isUsingItem() || player.isShiftKeyDown() || request.input.shiftKeyDown) return;
        FourBlockRun.assist(player, request.input);
    }
}

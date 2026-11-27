package dev.basubasuexe.quickinventory;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

public class QuickInventoryClient implements ClientModInitializer {
    private static KeyBinding shiftAllKey;
    private static KeyBinding takeAllKey;
    private static Transfer transfer;

    @Override
    public void onInitializeClient() {
        shiftAllKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.quickinventory.shift_all", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN,
            "key.categories.quickinventory"));
        takeAllKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.quickinventory.take_all", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN,
            "key.categories.quickinventory"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
    }

    private static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) return;

        if (transfer == null) {
            if (shiftAllKey.wasPressed()) start(client, true);
            else if (takeAllKey.wasPressed()) start(client, false);
        }
        if (transfer != null) transfer.tick(client);
    }

    private static void start(MinecraftClient client, boolean deposit) {
        if (client.player.currentScreenHandler != client.player.playerScreenHandler) {
            client.player.sendMessage(net.minecraft.text.Text.literal("Close the current screen first."), true);
            return;
        }
        if (!(client.crosshairTarget instanceof BlockHitResult hit)
                || client.crosshairTarget.getType() != HitResult.Type.BLOCK) {
            client.player.sendMessage(net.minecraft.text.Text.literal("Look directly at a chest or shulker box."), true);
            return;
        }
        transfer = new Transfer(hit, deposit);
        client.player.sendMessage(net.minecraft.text.Text.literal(
            deposit ? "Opening container... (Shift All)" : "Opening container... (Take All)"), true);
        client.interactionManager.interactBlock(client.player, net.minecraft.util.Hand.MAIN_HAND, hit);
    }

    private static class Transfer {
        private final BlockHitResult target;
        private final boolean deposit;
        private int waitTicks = 60;
        private int slotIndex = 0;
        private int moved = 0;
        private boolean opened = false;

        Transfer(BlockHitResult target, boolean deposit) {
            this.target = target;
            this.deposit = deposit;
        }

        void tick(MinecraftClient client) {
            if (client.player == null) { transfer = null; return; }
            if (waitTicks > 0) { waitTicks--; return; }

            var handler = client.player.currentScreenHandler;
            if (!opened) {
                if (handler == client.player.playerScreenHandler) {
                    // Keep waiting briefly for the server to open the screen.
                    waitTicks = 2;
                    return;
                }
                opened = true;
                slotIndex = deposit ? handler.slots.size() - 36 : 0;
            }

            if (handler == client.player.playerScreenHandler) {
                finish(client, "Container closed; transfer stopped.");
                return;
            }

            int containerSlots = handler.slots.size() - 36;
            if (containerSlots <= 0) { finish(client, "This container is not supported."); return; }

            int end = deposit ? handler.slots.size() : containerSlots;
            if (slotIndex >= end) {
                finish(client, "Done. Moved " + moved + " stack(s).");
                return;
            }

            int current = slotIndex++;
            if (handler.slots.get(current).hasStack()) {
                client.interactionManager.clickSlot(handler.syncId, current, 0, SlotActionType.QUICK_MOVE, client.player);
                moved++;
            }
            waitTicks = 3; // brief pause between transfers to avoid flooding clicks
        }

        private void finish(MinecraftClient client, String message) {
            if (client.player != null && client.player.currentScreenHandler != client.player.playerScreenHandler) {
                client.player.closeHandledScreen();
            }
            if (client.player != null) client.player.sendMessage(net.minecraft.text.Text.literal(message), true);
            transfer = null;
        }
    }
}

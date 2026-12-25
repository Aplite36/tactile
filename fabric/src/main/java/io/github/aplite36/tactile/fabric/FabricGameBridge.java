package io.github.aplite36.tactile.fabric;

import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.GameBridge;
import io.github.aplite36.tactile.fabric.gui.RadialMenuScreen;
import io.github.aplite36.tactile.fabric.mixin.KeyMappingAccessor;
import io.github.aplite36.tactile.fabric.mixin.SpectatorGuiAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.spectator.SpectatorGui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.spectator.SpectatorMenu;
import net.minecraft.client.gui.spectator.SpectatorMenuItem;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;

/** Minecraft 26.4's side of {@link GameBridge}. Runs on the client thread only. */
final class FabricGameBridge implements GameBridge {
    /** Entity.turn multiplies its arguments by this. */
    private static final double TURN_SCALE = 0.15;

    private final Minecraft mc;

    FabricGameBridge(Minecraft mc) {
        this.mc = mc;
    }

    @Override
    public boolean screenOpen() {
        return mc.gui.screen() != null;
    }

    @Override
    public void setMovement(float right, float forward) {
        TactileInput.setMovement(right, forward);
    }

    @Override
    public void setHeld(String id, boolean down) {
        if (Action.isKey(id)) {
            KeyMapping key = KeyMapping.get(Action.keyName(id));
            if (key != null) hold(key, down);
            return;
        }
        Action action = Action.builtin(id);
        if (action == null) return;
        Options o = mc.options;
        switch (action) {
            case JUMP -> TactileInput.jump = down;
            case SNEAK -> TactileInput.sneak = down;
            case SPRINT -> TactileInput.sprint = down;
            case ATTACK -> hold(o.keyAttack, down);
            case USE -> hold(o.keyUse, down);
            case PLAYER_LIST -> {
                o.keyPlayerList.setDown(down);
                TactileClient.loader().onKey(o.keyPlayerList, down);
            }
            case NONE -> {
            }
            default -> {
                if (down) press(id);
            }
        }
    }

    @Override
    public void press(String id) {
        if (Action.isKey(id)) {
            KeyMapping key = KeyMapping.get(Action.keyName(id));
            if (key != null) {
                click(key);
                TactileClient.loader().onKey(key, true);
                TactileClient.loader().onKey(key, false);
            }
            return;
        }
        Action action = Action.builtin(id);
        if (action == null || spectatorMenu(action)) return;
        Options o = mc.options;
        switch (action) {
            case ATTACK -> click(o.keyAttack);
            case USE -> click(o.keyUse);
            case PICK_BLOCK -> click(o.keyPickItem);
            case DROP -> click(o.keyDrop);
            case SWAP_OFFHAND -> click(o.keySwapOffhand);
            case INVENTORY -> click(o.keyInventory);
            case CHAT -> click(o.keyChat);
            case PERSPECTIVE -> click(o.keyTogglePerspective);
            case PAUSE -> mc.pauseGame(false);
            case HOTBAR_PREVIOUS -> scrollHotbar(-1);
            case HOTBAR_NEXT -> scrollHotbar(1);
            case QUICK_MENU -> TactileClient.toggleQuickMenu();
            case RADIAL_MENU -> {
                if (mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new RadialMenuScreen());
            }
            default -> {
            }
        }
    }

    /**
     * Spectators have a menu where the hotbar is, opened with the number keys. The buttons that
     * change slot open it and move in it, Pick block chooses and Drop closes. True if it used the action.
     */
    private boolean spectatorMenu(Action action) {
        if (mc.player == null || !mc.player.isSpectator()) return false;
        SpectatorGui gui = mc.gui.hud.getSpectatorGui();
        SpectatorMenu menu = ((SpectatorGuiAccessor) gui).tactile$getMenu();
        switch (action) {
            case HOTBAR_PREVIOUS, HOTBAR_NEXT, PICK_BLOCK -> {
                if (menu == null) {
                    gui.onHotbarSelected(0); // opens it
                    moveInSpectatorMenu(gui, 1);
                } else if (action == Action.PICK_BLOCK) {
                    gui.onHotbarActionKeyPressed();
                    // A list of players or teams opens with nothing selected.
                    if (gui.isMenuActive() && menu.getSelectedSlot() < 0) moveInSpectatorMenu(gui, 1);
                } else {
                    moveInSpectatorMenu(gui, action == Action.HOTBAR_NEXT ? 1 : -1);
                }
                return true;
            }
            case DROP -> {
                if (menu != null) menu.exit();
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Selects the next thing that can be chosen, going round at the ends. */
    private static void moveInSpectatorMenu(SpectatorGui gui, int dir) {
        SpectatorMenu menu = ((SpectatorGuiAccessor) gui).tactile$getMenu();
        int n = Inventory.getSelectionSize(), from = menu.getSelectedSlot();
        if (from < 0) from = dir > 0 ? -1 : 0;
        for (int step = 1; step <= n; step++) {
            int slot = Math.floorMod(from + dir * step, n);
            SpectatorMenuItem item = menu.getItem(slot);
            // Selecting a slot again would choose it.
            if (slot == menu.getSelectedSlot() || item == SpectatorMenu.EMPTY_SLOT || !item.isEnabled()) continue;
            gui.onHotbarSelected(slot);
            return;
        }
    }

    @Override
    public void turn(float yawDegrees, float pitchDegrees) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        // Looking through a spyglass slows the mouse to an eighth: the same here, or it can't be aimed.
        double scale = mc.options.getCameraType().isFirstPerson() && p.isScoping() ? TURN_SCALE * 8 : TURN_SCALE;
        double yaw = yawDegrees / scale, pitch = pitchDegrees / scale;
        mc.getTutorial().onMouse(yaw, pitch); // its "look around" step only counts turns it's told about
        p.turn(yaw, pitch);
    }

    @Override
    public boolean canPause() {
        return mc.isLocalServer() && !mc.isPaused() && mc.gui.screen() == null;
    }

    @Override
    public void hapticTick() {
        TactileClient.slotTick();
    }

    /** Held like a key: down now, and one click so the first hit or use happens at once. */
    private static void hold(KeyMapping key, boolean down) {
        key.setDown(down);
        if (down) click(key);
        TactileClient.loader().onKey(key, down);
    }

    private static void click(KeyMapping key) {
        KeyMappingAccessor a = (KeyMappingAccessor) key;
        a.tactile$setClickCount(a.tactile$getClickCount() + 1);
    }

    private void scrollHotbar(int dir) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        Inventory inv = p.getInventory();
        int n = Inventory.getSelectionSize();
        inv.setSelectedSlot(Math.floorMod(inv.getSelectedSlot() + dir, n));
    }
}

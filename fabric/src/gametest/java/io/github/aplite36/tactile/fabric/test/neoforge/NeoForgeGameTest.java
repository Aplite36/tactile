package io.github.aplite36.tactile.fabric.test.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.input.Action;
import io.github.aplite36.tactile.core.input.Control;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.mixin.neoforge.CreativeTabsAccessor;
import io.github.aplite36.tactile.fabric.test.ControlsGameTest;
import io.github.aplite36.tactile.fabric.test.old.ClientGameTestContext;
import io.github.aplite36.tactile.fabric.test.old.FabricClientGameTest;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** What only NeoForge has: pages of creative tabs, and key bindings with modifiers and contexts. */
public final class NeoForgeGameTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        try (var world = ctx.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            world.getServer().runCommand("gamemode creative @a");
            ctx.waitTicks(10);
            keys();
            creativePages();
        } finally {
            TactileClient.simulate(null);
        }
    }

    private void hold(ControllerState state, int ticks) {
        TactileClient.simulate(state);
        ctx.waitTicks(ticks);
    }

    private void bind(KeyMapping key) {
        ctx.runOnClient(mc -> TactileClient.config().bindings.put(Control.L4, Action.key(key.getName())));
    }

    private void keys() {
        String before = ctx.computeOnClient(mc -> TactileClient.config().action(Control.L4));
        int[] heard = new int[2];
        // How NeoForge mods usually listen for their keys
        Consumer<InputEvent.Key> listener = e -> {
            if (e.getAction() == InputConstants.PRESS && NeoForgeTests.WITH_CTRL.isActiveAndMatches(InputConstants.getKey(e.getKey(), e.getScanCode()))) heard[0]++;
            while (NeoForgeTests.WITH_CTRL.consumeClick()) heard[1]++;
        };
        NeoForge.EVENT_BUS.addListener(InputEvent.Key.class, listener);
        try {
            bind(NeoForgeTests.WITH_CTRL);
            // A button that is down when the controller appears does nothing
            hold(ControlsGameTest.press(), 2);
            hold(ControlsGameTest.press(Button.L4), 3);
            ControlsGameTest.check(ctx.computeOnClient(mc -> NeoForgeTests.WITH_CTRL.isDown()), "a button holds a Ctrl+M binding without Ctrl");
            ControlsGameTest.check(heard[0] == 1, "a mod that matches key events hears Ctrl+M once (" + heard[0] + ")");
            ControlsGameTest.check(heard[1] == 1, "a mod that counts clicks on key events gets one click (" + heard[1] + ")");
            hold(ControlsGameTest.press(), 2);
            ControlsGameTest.check(!ctx.computeOnClient(mc -> NeoForgeTests.WITH_CTRL.isDown()), "letting go of the button lets go of Ctrl+M");
            bind(NeoForgeTests.IN_MENUS);
            hold(ControlsGameTest.press(Button.L4), 3);
            ControlsGameTest.check(!ctx.computeOnClient(mc -> NeoForgeTests.IN_MENUS.isDown()), "a binding for menus stays up while playing");
            hold(ControlsGameTest.press(), 2);
            playerListWithCtrl();
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
            ctx.runOnClient(mc -> TactileClient.config().bindings.put(Control.L4, before));
        }
    }

    private void playerListWithCtrl() {
        KeyMapping list = ctx.computeOnClient(mc -> mc.options.keyPlayerList);
        InputConstants.Key key = list.getKey();
        ctx.runOnClient(mc -> {
            list.setKeyModifierAndCode(KeyModifier.CONTROL, key);
            TactileClient.config().bindings.put(Control.L4, Action.PLAYER_LIST.id());
        });
        hold(ControlsGameTest.press(Button.L4), 3);
        boolean shown = ctx.computeOnClient(mc -> list.isDown());
        hold(ControlsGameTest.press(), 2);
        ctx.runOnClient(mc -> list.setKeyModifierAndCode(KeyModifier.NONE, key));
        ControlsGameTest.check(shown, "a button shows the player list when its key needs Ctrl");
    }

    private void creativePages() {
        ctx.runOnClient(mc -> {
            NeoForgeTests.extraTabs = true;
            rebuildTabs(mc);
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
            // The game remembers the tab that an earlier test left open
            TactileClient.loader().openCreativeTab(screen(mc), CreativeModeTabs.tabs().getFirst());
        });
        hold(ControlsGameTest.press(), 3);
        ControlsGameTest.check(ctx.computeOnClient(mc -> ((CreativeTabsAccessor) mc.screen).tactile$pages().size()) == 2, "the example tabs make a second page");
        int count = ctx.computeOnClient(mc -> CreativeModeTabs.tabs().size());
        Object first = selected();
        Set<Object> seen = new HashSet<>();
        boolean onPage = true;
        for (int i = 0; i < count; i++) {
            seen.add(selected());
            onPage &= ctx.computeOnClient(mc -> screen(mc).getCurrentPage().getVisibleTabs().contains(CreativeTabsAccessor.tactile$selectedTab()));
            if (selected() instanceof CreativeModeTab tab && tab.getDisplayName().getString().equals("Example 2")) ctx.takeScreenshot("tactile-neoforge-second-page");
            hold(ControlsGameTest.press(Button.RB), 2);
            hold(ControlsGameTest.press(), 2);
        }
        ControlsGameTest.check(seen.size() == count, "R1 goes through every tab on both pages (" + seen.size() + " of " + count + ")");
        ControlsGameTest.check(onPage, "with the open tab always on the page shown");
        ControlsGameTest.check(selected() == first, "and comes back to the first");
        hold(ControlsGameTest.press(Button.LB), 2);
        hold(ControlsGameTest.press(), 2);
        ControlsGameTest.check(selected() == ctx.computeOnClient(mc -> CreativeModeTabs.tabs().get(count - 1)), "L1 goes back from the first tab to the last");
        ctx.runOnClient(mc -> {
            mc.setScreen(null);
            NeoForgeTests.extraTabs = false;
            rebuildTabs(mc);
        });
        ctx.waitTicks(2);
    }

    /** The game only fills the tabs again when something about them has changed, such as the operator tab. */
    private static void rebuildTabs(net.minecraft.client.Minecraft mc) {
        for (boolean operator : new boolean[]{true, false}) {
            CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), operator, mc.level.registryAccess());
        }
    }

    private static CreativeModeInventoryScreen screen(net.minecraft.client.Minecraft mc) {
        return (CreativeModeInventoryScreen) mc.screen;
    }

    private Object selected() {
        return ctx.computeOnClient(mc -> (Object) CreativeTabsAccessor.tactile$selectedTab());
    }
}

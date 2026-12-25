package io.github.aplite36.tactile.fabric.test;

import com.google.gson.Gson;
import io.github.aplite36.tactile.core.config.ProfileCode;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.haptics.grip.GripMixer;
import io.github.aplite36.tactile.core.haptics.grip.GripOutput;
import io.github.aplite36.tactile.core.haptics.grip.GripStream;
import io.github.aplite36.tactile.fabric.FabricHaptics;
import io.github.aplite36.tactile.fabric.ProfileStore;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.gui.QuickMenuScreen;
import io.github.aplite36.tactile.fabric.gui.RenameProfileScreen;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.CommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.SignEditScreen;
import net.minecraft.client.gui.screens.inventory.StructureBlockEditScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.tutorial.TutorialSteps;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.FULL;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.IDLE;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.check;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.press;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.state;
import static io.github.aplite36.tactile.fabric.test.SettingsGameTest.highlighted;
import static io.github.aplite36.tactile.fabric.test.SettingsGameTest.tap;

/** One check for each bug found by reading the code through. A failure doesn't stop the ones after it. */
public final class ReviewGameTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private TestSingleplayerContext world;
    private final List<String> failed = new ArrayList<>();

    private interface Step {
        void run() throws Exception;
    }

    private void step(String name, Step s) {
        try {
            s.run();
        } catch (Exception | AssertionError e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            System.out.println("[review] FAILED " + name + ": " + cause);
            failed.add(name + ": " + cause);
        } finally {
            TactileClient.simulate(IDLE);
            ctx.runOnClient(mc -> {
                mc.gui.setScreen(null);
                try {
                    field(FabricHaptics.class, "engine").set(TactileClient.haptics(), null);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            ctx.waitTicks(3);
        }
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(IDLE);
        try (TestSingleplayerContext w = ctx.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            world = w;
            ctx.waitTicks(40);
            command("gamemode survival @a");
            command("effect give @p minecraft:resistance infinite 5 true");
            String before = ctx.computeOnClient(mc -> new Gson().toJson(TactileClient.config()));
            step("profile files", this::profileFiles);
            step("broken profile file", this::brokenProfileFile);
            step("copied profile file", this::copiedProfileFile);
            step("broken settings file", this::brokenSettingsFile);
            step("settings file broken while playing", this::settingsBrokenWhilePlaying);
            step("quick taps", this::quickTaps);
            step("boat steering", this::boatSteering);
            step("changing a key", this::changingAKey);
            step("one Tactile button", this::oneTactileButton);
            step("look tutorial", this::lookTutorial);
            step("quick menu over a sign", this::quickMenuOverASign);
            step("quick menu over a command block", this::quickMenuOverACommandBlock);
            step("quick menu over an anvil", this::quickMenuOverAnAnvil);
            step("quick menu over a structure block", this::quickMenuOverAStructureBlock);
            step("button held as the controller comes back", this::heldOnReturn);
            step("settings after a profile switch", this::settingsAfterAProfileSwitch);
            step("settings after a resize", this::settingsAfterAResize);
            step("page opened with the mouse", this::pageOpenedWithTheMouse);
            step("delete after a switch", this::deleteAfterASwitch);
            step("press to find", this::pressToFind);
            step("rename after a resize", this::renameAfterAResize);
            step("slider dragged past its end", this::sliderPastItsEnd);
            step("loop stopped at once", this::loopStoppedAtOnce);
            step("loop pushed out", this::loopPushedOut);
            step("startup tune sides", this::startupTuneSides);
            step("effects after a stall", this::effectsAfterAStall);
            step("side you were hit from", this::sideYouWereHitFrom);
            step("button held as the controller comes back in game", this::heldOnReturnInGame);
            step("saves that fail", this::savesThatFail);
            step("delete after moving away", this::deleteAfterMovingAway);
            step("toggled sneak and death", this::toggledSneakAndDeath);
            step("startup tune at launch", this::startupTuneAtLaunch);
            step("sounds after a resource reload", this::soundsAfterAReload);
            ctx.runOnClient(mc -> TactileClient.useProfile(new Gson().fromJson(before, TactileConfig.class)));
        } finally {
            TactileClient.simulate(null);
        }
        check(failed.isEmpty(), "every review check passes " + failed);
    }

    // ---- helpers

    private void command(String c) {
        world.getServer().runCommand(c);
    }

    private void hold(ControllerState s, int ticks) {
        TactileClient.simulate(s);
        ctx.waitTicks(ticks);
    }

    private static List<AbstractWidget> widgets(ContainerEventHandler in) {
        List<AbstractWidget> out = new ArrayList<>();
        for (GuiEventListener c : in.children()) {
            if (c instanceof AbstractWidget w) out.add(w);
            if (c instanceof ContainerEventHandler inner) out.addAll(widgets(inner));
        }
        return out;
    }

    private static AbstractWidget named(Screen s, String name) {
        return widgets(s).stream().filter(w -> w.getMessage().getString().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("no " + name + " on " + s));
    }

    private static MouseButtonEvent mouse(double x, double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    private static Path fresh() throws Exception {
        return Files.createTempDirectory("tactile-review");
    }

    private static ProfileStore store(Path dir) throws Exception {
        Constructor<ProfileStore> c = ProfileStore.class.getDeclaredConstructor(Path.class);
        c.setAccessible(true);
        return c.newInstance(dir);
    }

    private static TactileConfig named(String profile, float yaw) {
        TactileConfig c = new TactileConfig();
        c.profile = profile;
        c.camera.yawSpeed = yaw;
        return c;
    }

    private static String code(TactileConfig c) {
        return ProfileCode.encode(new Gson().toJson(c));
    }

    // ---- profiles and the settings file

    private void profileFiles() throws Exception {
        Path dir = fresh();
        ProfileStore store = store(dir);
        TactileConfig current = named("Default", 100);
        TactileConfig a = store.importCode(current, code(named("Fun!", 200))), b = store.importCode(current, code(named("Fun?", 300)));
        check(a != null && b != null, "both codes are read");
        check(store.load(current, a.profile).camera.yawSpeed == 200 && store.load(current, b.profile).camera.yawSpeed == 300,
                "two profiles whose names differ by a mark keep their own settings");
        TactileConfig fire = store.importCode(current, code(named("\uD83D\uDD25", 400)));
        TactileConfig ice = store.importCode(current, code(named("\uD83E\uDDCA", 500)));
        check(store.load(current, fire.profile).camera.yawSpeed == 400 && store.load(current, ice.profile).camera.yawSpeed == 500,
                "two profiles named with an emoji keep their own settings");
        check(!store.rename(current, "Fun."), "a name that would take another profile's file is refused");
        check(store.rename(current, "DEFAULT") && store.names(current).contains("DEFAULT"), "changing only the capitals works");
        check(store.load(current, a.profile).camera.yawSpeed == 200, "and nothing else was overwritten");
        current = store.load(current, a.profile);
        for (String n : store.names(current)) if (!n.equals(current.profile)) store.delete(current, n);
        check(store.names(current).size() == 1, "every other profile can be deleted " + store.names(current));
    }

    private void brokenProfileFile() throws Exception {
        Path dir = fresh();
        ProfileStore store = store(dir);
        Files.writeString(dir.resolve("Bridging.json"), "{ \"camera\": { \"yawSpeed\": 300, }} oops");
        store.importCode(named("Default", 100), code(named("Bridging", 200)));
        check(Files.readString(dir.resolve("Bridging.json")).contains("oops"), "a profile file with a typo isn't written over");
    }

    private void copiedProfileFile() throws Exception {
        Path dir = fresh();
        ProfileStore store = store(dir);
        TactileConfig current = named("Default", 100);
        store.saveCurrent(current);
        Files.writeString(dir.resolve("Copied.json"), Files.readString(dir.resolve("Default.json")).replace("100.0", "250.0"));
        check(store.names(current).contains("Copied"), "a profile file copied by hand is listed by its file name " + store.names(current));
        check(store.load(current, "Copied").camera.yawSpeed == 250, "and can be picked");
        store.delete(current, "Copied");
        check(!Files.exists(dir.resolve("Copied.json")), "and deleted");
    }

    private void brokenSettingsFile() throws Exception {
        for (String broken : new String[]{"{ \"profile\": ", "", null}) {
            Path dir = fresh();
            ProfileStore profiles = store(dir.resolve("profiles"));
            profiles.saveCurrent(named("Default", 123));
            if (broken != null) Files.writeString(dir.resolve("tactile_controller.json"), broken);
            Class<?> type = Class.forName("io.github.aplite36.tactile.fabric.ConfigStore");
            Constructor<?> c = type.getDeclaredConstructor(Path.class);
            c.setAccessible(true);
            Method start = TactileClient.class.getDeclaredMethod("startingConfig", type, ProfileStore.class);
            start.setAccessible(true);
            TactileConfig got = (TactileConfig) start.invoke(null, c.newInstance(dir.resolve("tactile_controller.json")), profiles);
            check(got.camera.yawSpeed == 123, "with a settings file of '" + broken + "' the saved profile is used");
            check(profiles.load(got, "Default").camera.yawSpeed == 123, "and isn't written over");
            if (broken != null) check(Files.exists(dir.resolve("tactile_controller.json.broken")), "the broken file is kept");
        }
    }

    private void settingsBrokenWhilePlaying() throws Exception {
        Path file = TactileClient.loader().configDir().resolve("tactile_controller.json");
        ctx.runOnClient(mc -> {
            TactileClient.config().camera.yawSpeed = 222;
            TactileClient.saveConfig();
        });
        Files.writeString(file, Files.readString(file).replace("222.0", "333.0"));
        ctx.waitTicks(45);
        check(ctx.computeOnClient(mc -> TactileClient.config().camera.yawSpeed) == 333, "an edit while playing is picked up");
        String typo = Files.readString(file).replace("333.0,", "444.0,,,");
        Files.writeString(file, typo);
        ctx.waitTicks(45);
        check(ctx.computeOnClient(mc -> TactileClient.config().camera.yawSpeed) == 333, "a typo in an edit keeps the settings in use");
        check(Files.readString(file).equals(typo), "and leaves the file as it was, to be put right");
        Files.writeString(file, typo.replace("444.0,,,", "444.0,"));
        ctx.waitTicks(45);
        check(ctx.computeOnClient(mc -> TactileClient.config().camera.yawSpeed) == 444, "putting it right works");
    }

    // ---- playing

    private void quickTaps() {
        ctx.runOnClient(mc -> {
            TactileClient.simulate(press(Button.Y));
            TactileClient.simulate(IDLE);
        });
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() != null), "a press and release between two ticks still opens the inventory");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
        int slot = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
        ctx.runOnClient(mc -> {
            TactileClient.simulate(press(Button.RB));
            TactileClient.simulate(IDLE);
        });
        ctx.waitTicks(4);
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) == (slot + 1) % 9, "and moves the hotbar once, not twice");
    }

    private void boatSteering() {
        hold(state(0, FULL / 4, FULL * 95 / 100, 0, 0, 0, 0), 3);
        check(ctx.computeOnClient(mc -> {
            var k = mc.player.input.keyPresses;
            return k.forward() && !k.left() && !k.right() && !k.backward();
        }), "pushing nearly straight ahead doesn't also hold left or right, which boats steer by");
        check(ctx.computeOnClient(mc -> mc.player.input.getMoveVector().x != 0), "walking still follows the stick exactly");
        hold(state(0, FULL * 7 / 10, FULL * 7 / 10, 0, 0, 0, 0), 3);
        check(ctx.computeOnClient(mc -> mc.player.input.keyPresses.forward() && mc.player.input.keyPresses.right()), "a diagonal holds both");
        hold(state(0, FULL / 5, 0, 0, 0, 0, 0), 3);
        check(ctx.computeOnClient(mc -> mc.player.input.keyPresses.right()), "a small push to one side alone still counts");
    }

    private void lookTutorial() {
        command("execute as @p at @s run tp @s ~ ~ ~ 0 0");
        ctx.runOnClient(mc -> mc.getTutorial().setStep(TutorialSteps.MOVEMENT));
        hold(state(0, 0, FULL, FULL / 2, 0, 0, 0), 60);
        hold(state(0, 0, FULL, FULL / 2, 0, 0, 0), 60);
        TutorialSteps now = ctx.computeOnClient(mc -> mc.options.tutorialStep);
        ctx.runOnClient(mc -> mc.getTutorial().setStep(TutorialSteps.NONE));
        check(now != TutorialSteps.MOVEMENT, "walking and looking with the sticks finishes the first tutorial step");
    }

    private void toggledSneakAndDeath() {
        ctx.runOnClient(mc -> TactileClient.config().movement.sneakMode = TactileConfig.SneakMode.TOGGLE);
        tap(ctx, Button.L3);
        check(ctx.computeOnClient(mc -> mc.player.input.keyPresses.shift()), "L3 toggles sneak on");
        command("kill @p");
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> mc.player.respawn());
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.player.isAlive() && !mc.player.input.keyPresses.shift()), "sneak is off after dying");
    }

    // ---- the game's own screens

    private void changingAKey() {
        for (ControllerState s : List.of(state(0, 0, FULL, 0, 0, 0, 0), state(0, 0, 0, 0, 0, 0, FULL), state(0, 0, 0, 0, FULL, 0, 0))) {
            ctx.runOnClient(mc -> mc.gui.setScreen(new KeyBindsScreen(null, mc.options)));
            hold(IDLE, 3);
            String key = ctx.computeOnClient(mc -> mc.options.keyShift.saveString());
            ctx.runOnClient(mc -> ((KeyBindsScreen) mc.gui.screen()).selectedKey = mc.options.keyShift);
            hold(s, 6);
            String now = ctx.computeOnClient(mc -> mc.options.keyShift.saveString());
            boolean waiting = ctx.computeOnClient(mc -> ((KeyBindsScreen) mc.gui.screen()).selectedKey != null);
            ctx.runOnClient(mc -> {
                mc.options.keyShift.setKey(mc.options.keyShift.getDefaultKey());
                net.minecraft.client.KeyMapping.resetMapping();
            });
            check(key.equals(now) && waiting, "a stick or trigger doesn't set the key being changed: was " + key + ", now " + now + ", still waiting " + waiting);
            hold(IDLE, 2);
        }
    }

    private void oneTactileButton() {
        String name = net.minecraft.network.chat.Component.translatable("tactile_controller.controls_button").getString();
        ctx.runOnClient(mc -> {
            Screen controls = new ControlsScreen(null, mc.options);
            for (int i = 0; i < 3; i++) {
                mc.gui.setScreen(controls);
                mc.gui.setScreen(new ChatScreen("", false));
            }
            mc.gui.setScreen(controls);
        });
        long buttons = ctx.computeOnClient(mc -> widgets(mc.gui.screen()).stream().filter(w -> w.getMessage().getString().equals(name)).count());
        check(buttons == 1, "Controls has one Tactile button after coming back to it, has " + buttons);
    }

    /** One spot for the server and the client: the player may be drifting over a block's edge. */
    private net.minecraft.core.BlockPos placeInFront(String block) {
        var at = ctx.computeOnClient(mc -> mc.player.blockPosition().south(3));
        command("setblock " + at.getX() + " " + at.getY() + " " + at.getZ() + " minecraft:" + block);
        ctx.waitTicks(5);
        return at;
    }

    private void quickMenuOverASign() {
        var at = placeInFront("oak_sign");
        ctx.runOnClient(mc -> {
            var sign = (net.minecraft.world.level.block.entity.SignBlockEntity) mc.level.getBlockEntity(at);
            mc.gui.setScreen(new SignEditScreen(sign, net.minecraft.world.level.block.entity.SignTextSlot.values()[0], false));
        });
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof AbstractSignEditScreen), "the sign screen is open");
        world.getServer().runOnServer(server -> ((net.minecraft.world.level.block.entity.SignBlockEntity) server.overworld().getBlockEntity(at))
                .setAllowedPlayerEditor(server.getPlayerList().getPlayers().getFirst().getUUID()));
        tap(ctx, Button.DPAD_DOWN, Button.A);
        Screen sign = ctx.computeOnClient(mc -> mc.gui.screen());
        overAndBack(sign);
        check(ctx.computeOnClient(mc -> TactileClient.keyboardShown()), "the keyboard is back up on the sign");
        check(signText(at).isEmpty(), "nothing was sent while it was only covered");
        tap(ctx, Button.A, Button.MENU);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null) && signText(at).length() == 2, "a letter from before the quick menu and one from after are on the sign: " + signText(at) + ", now on " + ctx.computeOnClient(mc -> mc.gui.screen()));

        // Something else takes over while it's covered: what was typed is kept, as if the sign had been closed.
        var second = placeInFront("birch_sign");
        ctx.runOnClient(mc -> mc.gui.setScreen(new SignEditScreen((net.minecraft.world.level.block.entity.SignBlockEntity) mc.level.getBlockEntity(second),
                net.minecraft.world.level.block.entity.SignTextSlot.values()[0], false)));
        world.getServer().runOnServer(server -> ((net.minecraft.world.level.block.entity.SignBlockEntity) server.overworld().getBlockEntity(second))
                .setAllowedPlayerEditor(server.getPlayerList().getPlayers().getFirst().getUUID()));
        ctx.waitTicks(3);
        if (!TactileClient.keyboardShown()) tap(ctx, Button.DPAD_DOWN);
        tap(ctx, Button.A, Button.STEAM);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        for (int i = 0; i < 20 && signText(second).isEmpty(); i++) ctx.waitTicks(5);
        check(signText(second).length() == 1, "a sign left from the quick menu keeps its text: " + signText(second));
    }

    /** Steam opens the quick menu, pausing the world, and Steam again brings the very same screen back. */
    private void overAndBack(Screen was) {
        tap(ctx, Button.STEAM);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof QuickMenuScreen), "Steam opens the quick menu over it");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(net.minecraft.client.Minecraft::isPaused), "which pauses the world");
        tap(ctx, Button.STEAM);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == was && mc.isPaused() == was.isPauseScreen()), "Steam again goes back to it");
    }

    private String signText(net.minecraft.core.BlockPos at) {
        String all = world.getServer().computeOnServer(server -> server.overworld().getBlockEntity(at).saveWithoutMetadata(server.registryAccess()).toString());
        var m = java.util.regex.Pattern.compile("(?:front|back)_text:\\{[^}]*?messages:\\[(.*?)\\]").matcher(all);
        String text = "";
        while (m.find()) text += m.group(1).replaceAll("[^a-z]", "");
        return text;
    }

    private void quickMenuOverAnAnvil() {
        command("give @a stone_sword");
        var at = placeInFront("anvil");
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst()
                .openMenu(server.overworld().getBlockState(at).getMenuProvider(server.overworld(), at)));
        ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AnvilScreen);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int from = menu.slots.stream().filter(x -> x.getItem().is(net.minecraft.world.item.Items.STONE_SWORD)).findFirst().orElseThrow().index;
            mc.gameMode.handleContainerInput(menu.containerId, from, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player);
        });
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> ((EditBox) widgets(mc.gui.screen()).stream().filter(w -> w instanceof EditBox).findFirst().orElseThrow()).setValue("Slicer"));
        ctx.waitTicks(3);
        overAndBack(ctx.computeOnClient(mc -> mc.gui.screen()));
        check(ctx.computeOnClient(mc -> widgets(mc.gui.screen()).stream().anyMatch(w -> w instanceof EditBox e && e.getValue().equals("Slicer"))),
                "the new name is still typed in the anvil");
        // From the quick menu into the settings, then all the way back.
        Screen anvil = ctx.computeOnClient(mc -> mc.gui.screen());
        tap(ctx, Button.STEAM, Button.DPAD_DOWN, Button.A);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> !(mc.gui.screen() instanceof QuickMenuScreen) && mc.gui.screen() != anvil), "a page opens from the quick menu");
        for (int i = 0; i < 4 && ctx.computeOnClient(mc -> mc.gui.screen() != anvil && mc.gui.screen() != null); i++) tap(ctx, Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == anvil && mc.player.containerMenu.getSlot(2).getItem().getHoverName().getString().equals("Slicer")),
                "and the anvil still has the renamed sword ready");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(3);
        command("clear @a");
    }

    private void quickMenuOverACommandBlock() {
        var at = placeInFront("command_block");
        ctx.runOnClient(mc -> mc.gui.setScreen(new CommandBlockEditScreen(
                (net.minecraft.world.level.block.entity.CommandBlockEntity) mc.level.getBlockEntity(at))));
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> {
            ((CommandBlockEditScreen) mc.gui.screen()).updateGui();
            ((EditBox) widgets(mc.gui.screen()).stream().filter(w -> w instanceof EditBox).findFirst().orElseThrow()).setValue("say hello");
        });
        overAndBack(ctx.computeOnClient(mc -> mc.gui.screen()));
        check(ctx.computeOnClient(mc -> widgets(mc.gui.screen()).stream().anyMatch(w -> w instanceof EditBox e && e.getValue().equals("say hello"))),
                "Steam doesn't lose the command being typed");
    }

    private void quickMenuOverAStructureBlock() {
        var at = placeInFront("structure_block");
        ctx.runOnClient(mc -> mc.gui.setScreen(new StructureBlockEditScreen(
                (net.minecraft.world.level.block.entity.StructureBlockEntity) mc.level.getBlockEntity(at))));
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> ((EditBox) widgets(mc.gui.screen()).stream().filter(w -> w instanceof EditBox).findFirst().orElseThrow()).setValue("my_house"));
        overAndBack(ctx.computeOnClient(mc -> mc.gui.screen()));
        check(ctx.computeOnClient(mc -> widgets(mc.gui.screen()).stream().anyMatch(w -> w instanceof EditBox e && e.getValue().equals("my_house"))),
                "Steam doesn't lose the structure name being typed");
    }

    // ---- Tactile's screens

    private void heldOnReturn() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null)));
        hold(IDLE, 3);
        hold(null, 5);
        hold(press(Button.B), 4);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof SettingsScreen), "B already down as the controller comes back doesn't close the menu");
        hold(IDLE, 3);
        tap(ctx, Button.B);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "a fresh press does");
    }

    private void settingsAfterAProfileSwitch() {
        ctx.runOnClient(mc -> {
            TactileClient.profiles().importCode(TactileClient.config(), code(named("Review", 270)));
            mc.gui.setScreen(new SettingsScreen(null));
        });
        hold(IDLE, 3);
        String at = highlighted(ctx);
        tap(ctx, Button.STEAM);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof QuickMenuScreen), "the quick menu opens over settings");
        String was = ctx.computeOnClient(mc -> TactileClient.config().profile);
        tap(ctx, Button.RB, Button.STEAM);
        check(!was.equals(ctx.computeOnClient(mc -> TactileClient.config().profile)), "R1 switches profile");
        check(highlighted(ctx).equals(at), "the highlight is still on " + at + ", is on " + highlighted(ctx));
        float before = ctx.computeOnClient(mc -> TactileClient.config().camera.yawSpeed);
        tap(ctx, Button.DPAD_RIGHT);
        check(ctx.computeOnClient(mc -> TactileClient.config().camera.yawSpeed) != before, "a change after the switch goes to the profile in use");
        ctx.runOnClient(mc -> TactileClient.profiles().delete(TactileClient.config(), was.equals("Review") ? "" : was));
    }

    private void settingsAfterAResize() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null)));
        ctx.waitTicks(2);
        tap(ctx, Button.DPAD_DOWN);
        String at = highlighted(ctx);
        ctx.runOnClient(mc -> {
            Screen s = mc.gui.screen();
            s.resize(s.width - 80, s.height);
        });
        ctx.waitTicks(2);
        String wrong = ctx.computeOnClient(mc -> {
            var list = (AbstractSelectionList<?>) mc.gui.screen().children().stream().filter(c -> c instanceof AbstractSelectionList<?>).findFirst().orElseThrow();
            return list.getRowWidth() == list.getWidth() - 20 ? "" : "rows " + list.getRowWidth() + " in a list " + list.getWidth();
        });
        String now = highlighted(ctx);
        ctx.runOnClient(mc -> mc.gui.screen().resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()));
        check(wrong.isEmpty(), "rows fit the list after the window changes size: " + wrong);
        check(now.equals(at), "with the highlight still on " + at + ", was on " + now);
    }

    private void pageOpenedWithTheMouse() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null)));
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            AbstractWidget door = named(mc.gui.screen(), "Advanced");
            mc.gui.screen().mouseClicked(mouse(door.getX() + 20, door.getY() + 5), false);
            mc.gui.screen().mouseReleased(mouse(door.getX() + 20, door.getY() + 5));
        });
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).page()) == SettingsScreen.Page.ADVANCED, "a click opens Advanced");
        check(ctx.computeOnClient(mc -> mc.gui.screen().children().contains(mc.gui.screen().getFocused())), "the focus is on something that's on the page");
        tap(ctx, Button.DPAD_DOWN);
        check(ctx.computeOnClient(mc -> ((SettingsScreen) mc.gui.screen()).rowNames().getFirst()).equals(highlighted(ctx)), "the D-pad works after a mouse click, highlight on '" + highlighted(ctx) + "'");
    }

    private void deleteAfterASwitch() {
        List<String> names = ctx.computeOnClient(mc -> {
            ProfileStore p = TactileClient.profiles();
            p.importCode(TactileClient.config(), code(named("Keep one", 270)));
            p.importCode(TactileClient.config(), code(named("Keep two", 270)));
            SettingsScreen s = new SettingsScreen(null, SettingsScreen.Section.SETUP);
            mc.gui.setScreen(s);
            s.openPage(SettingsScreen.Page.PROFILES);
            return p.names(TactileClient.config());
        });
        ctx.waitTicks(3);
        choose("Delete");
        choose("Keep one");
        check(ctx.computeOnClient(mc -> TactileClient.config().profile).equals("Keep one"), "picking a profile switches to it");
        choose("Delete");
        List<String> after = ctx.computeOnClient(mc -> TactileClient.profiles().names(TactileClient.config()));
        check(after.equals(names), "one press on Delete doesn't delete a profile picked since the last press: " + names + " became " + after);
    }

    /** Puts the highlight on a row and presses A. */
    private void choose(String row) {
        for (int i = 0; i < 40 && !highlighted(ctx).equals(row); i++) tap(ctx, i < 20 ? Button.DPAD_DOWN : Button.DPAD_UP);
        check(highlighted(ctx).equals(row), "the D-pad reaches " + row);
        tap(ctx, Button.A);
    }

    private void pressToFind() {
        ctx.runOnClient(mc -> {
            var s = new TactileControlsScreen(null);
            mc.gui.setScreen(s);
            s.startListening();
        });
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> mc.gui.screen().keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0, false)));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ((TactileControlsScreen) mc.gui.screen()).popup()) == TactileControlsScreen.Popup.NONE,
                "Enter doesn't press the page behind while it waits for a button");
        TactileClient.simulate(null);
        ctx.waitTicks(140);
        check(ctx.computeOnClient(mc -> !((TactileControlsScreen) mc.gui.screen()).isListening()), "waiting for a button ends by itself with no controller");
    }

    private void renameAfterAResize() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new RenameProfileScreen(null)));
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> {
            ((EditBox) mc.gui.screen().getFocused()).setValue("Half typed");
            mc.gui.screen().resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        });
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ((EditBox) mc.gui.screen().getFocused()).getValue()).equals("Half typed"), "a resize keeps the name being typed");
    }

    private void sliderPastItsEnd() {
        ctx.runOnClient(mc -> mc.gui.setScreen(new SettingsScreen(null, SettingsScreen.Section.MENUS)));
        ctx.waitTicks(3);
        float speed = ctx.computeOnClient(mc -> {
            AbstractWidget row = named(mc.gui.screen(), net.minecraft.network.chat.Component.translatable("tactile_controller.option.trackpad_speed").getString());
            double y = row.getY() + row.getHeight() / 2.0, x = row.getRight() - 70;
            Screen s = mc.gui.screen();
            s.mouseClicked(mouse(x, y), false);
            s.mouseDragged(mouse(row.getX() + 5, y), -150, 0);
            s.mouseReleased(mouse(row.getX() + 5, y));
            return TactileClient.config().menus.trackpadSpeed;
        });
        ctx.runOnClient(mc -> TactileClient.config().menus.trackpadSpeed = 1);
        check(Math.abs(speed - 0.2f) < 0.001, "dragging a slider left past its end takes it to the lowest value, was " + speed);
    }

    // ---- haptics, with a mixer but no controller to send to

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static GripMixer attachMixer() throws Exception {
        GripStream.Format format = GripStream.Format.values()[0];
        GripMixer mixer = new GripMixer(format.rate);
        Constructor<?> c = Class.forName("io.github.aplite36.tactile.fabric.FabricHaptics$Engine").getDeclaredConstructors()[0];
        c.setAccessible(true);
        field(FabricHaptics.class, "engine").set(TactileClient.haptics(), c.newInstance(format, mixer, new GripOutput(format), null));
        return mixer;
    }

    /** One tick of gliding, or of not gliding. */
    private static void wind(boolean blowing) throws Exception {
        TactileClient.config().haptics.setFull(TactileClient.haptics().library().groups(), true);
        Object loop = field(FabricHaptics.class, "elytra").get(TactileClient.haptics());
        Method update = loop.getClass().getDeclaredMethod("update", boolean.class, double.class, String.class);
        update.setAccessible(true);
        update.invoke(loop, blowing, 0.8, "fly_speed");
    }

    /** How loud the next tenth of a second is on each side. */
    private static double[] sides(GripMixer mixer) {
        int n = mixer.rate() / 10;
        float[] l = new float[n], r = new float[n];
        mixer.mix(l, r, n);
        double[] sum = new double[2];
        for (int i = 0; i < n; i++) {
            sum[0] += Math.abs(l[i]);
            sum[1] += Math.abs(r[i]);
        }
        return sum;
    }

    private void loopStoppedAtOnce() throws Exception {
        GripMixer mixer = attachMixer();
        ctx.runOnClient(mc -> wind(true));
        ctx.runOnClient(mc -> wind(false));
        ctx.waitTicks(60);
        check(mixer.voiceCount() == 0, "wind that stopped before its sound was ready doesn't start and blow for good");
    }

    private void startupTuneSides() throws Exception {
        GripMixer mixer = attachMixer();
        ctx.runOnClient(mc -> TactileClient.haptics().startup());
        ctx.waitTicks(40);
        check(mixer.voiceCount() > 0, "the tune plays");
        double[] first = sides(mixer);
        double left = first[0], right = first[1];
        check(Math.abs(left - right) > 0.01 * (left + right), "its notes sit on different sides, left " + left + " right " + right);
    }

    /** All inside one tick: the game's own tick stops the wind of a player who isn't gliding. */
    private void loopPushedOut() throws Exception {
        GripMixer mixer = attachMixer();
        long end = System.currentTimeMillis() + 10_000;
        boolean[] cut = new boolean[1], back = new boolean[1];
        ctx.runOnClient(mc -> {
            while (System.currentTimeMillis() < end && !back[0]) {
                wind(true);
                Thread.sleep(50);
                if (!cut[0] && mixer.voiceCount() > 0) {
                    mixer.stopAll();
                    cut[0] = true;
                } else if (cut[0] && mixer.voiceCount() > 0) {
                    back[0] = true;
                }
            }
            wind(false);
        });
        check(cut[0], "the wind plays while gliding");
        check(back[0], "and comes back after stronger effects pushed it out");
    }

    private void effectsAfterAStall() throws Exception {
        GripMixer mixer = attachMixer();
        ctx.runOnClient(mc -> TactileClient.haptics().convertNow("hurt", mixer.rate()));
        ctx.runOnClient(mc -> TactileClient.haptics().play("hurt"));
        ctx.waitTicks(10);
        check(mixer.voiceCount() > 0, "an effect plays");
        mixer.stopAll();
        ((java.util.concurrent.ExecutorService) field(FabricHaptics.class, "worker").get(TactileClient.haptics())).execute(() -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException ignored) {
            }
        });
        ctx.runOnClient(mc -> TactileClient.haptics().play("hurt"));
        ctx.waitTicks(50);
        check(mixer.voiceCount() == 0, "one held up for over a second isn't played late");
    }

    private void sideYouWereHitFrom() throws Exception {
        command("effect clear @a");
        command("effect give @p minecraft:instant_health 1 5");
        command("execute as @p at @s run tp @s ~ ~ ~ 0 0");
        ctx.waitTicks(5);
        try {
            for (int side : new int[]{1, -1, 1}) {
                GripMixer mixer = attachMixer();
                // Facing +Z, so +X is on the left.
                command("execute as @p at @s run damage @s 1 minecraft:arrow at ~" + 5 * side + " ~ ~");
                ctx.waitTicks(15);
                double[] felt = sides(mixer);
                check(felt[0] + felt[1] > 0, "a hit is felt");
                check(side > 0 ? felt[0] > 2 * felt[1] : felt[1] > 2 * felt[0],
                        "a hit from the " + (side > 0 ? "left" : "right") + " is felt on that side, left " + felt[0] + " right " + felt[1]);
                ctx.waitTicks(15);
            }
        } finally {
            command("effect give @p minecraft:resistance infinite 5 true");
        }
    }

    private void soundsAfterAReload() throws Exception {
        var clips = (java.util.Map<?, ?>) field(FabricHaptics.class, "clips").get(TactileClient.haptics());
        ctx.runOnClient(mc -> TactileClient.haptics().convertNow("hurt", 4000));
        check(!clips.isEmpty(), "converted sounds are kept");
        var reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone(), 1200);
        ctx.waitTicks(5);
        check(clips.isEmpty(), "until the resource packs change");
    }

    private void heldOnReturnInGame() {
        hold(IDLE, 3);
        hold(null, 5);
        hold(press(Button.Y), 4);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Y already down as the controller comes back doesn't open the inventory");
        hold(IDLE, 3);
        tap(ctx, Button.Y);
        check(ctx.computeOnClient(mc -> mc.gui.screen() != null), "a fresh press does");
    }

    /** A file where the folder should be stands in for a full disk. */
    private void savesThatFail() throws Exception {
        Path file = Files.createTempFile("tactile-test", "");
        ProfileStore broken = store(file.resolve("profiles"));
        TactileConfig c = new TactileConfig();
        c.profile = "Mine";
        String code = broken.export(c);
        check(broken.importCode(c, code) == null, "a code that couldn't be saved isn't added");
        check(broken.create(c) == null && broken.duplicate(c) == null && broken.load(c, "Mine") == null,
                "the profile in use stays when it couldn't be saved");
        check(!broken.rename(c, "Yours") && c.profile.equals("Mine"), "and so does its name");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.toastManager().getToast(net.minecraft.client.gui.components.toasts.SystemToast.class,
                (net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId) constant("TOAST")) != null), "the player is told");
        Files.delete(file);
    }

    private static Object constant(String name) {
        try {
            return field(TactileClient.class, name).get(null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void deleteAfterMovingAway() {
        ctx.runOnClient(mc -> {
            TactileClient.useProfile(TactileClient.profiles().create(TactileClient.config()));
            SettingsScreen s = new SettingsScreen(null, SettingsScreen.Section.SETUP);
            mc.gui.setScreen(s);
            s.openPage(SettingsScreen.Page.PROFILES);
        });
        hold(IDLE, 3);
        String mine = ctx.computeOnClient(mc -> TactileClient.config().profile);
        choose("Delete");
        tap(ctx, Button.DPAD_UP, Button.DPAD_DOWN);
        choose("Delete");
        check(ctx.computeOnClient(mc -> TactileClient.config().profile).equals(mine), "leaving Delete and coming back asks again");
        tap(ctx, Button.A);
        check(!ctx.computeOnClient(mc -> TactileClient.config().profile).equals(mine), "two presses in a row delete");
        String next = ctx.computeOnClient(mc -> {
            TactileClient.useProfile(TactileClient.profiles().create(TactileClient.config()));
            ((SettingsScreen) mc.gui.screen()).openPage(SettingsScreen.Page.PROFILES);
            return TactileClient.config().profile;
        });
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            mc.setLastInputType(net.minecraft.client.InputType.MOUSE);
            mc.gui.screen().mouseScrolled(mc.gui.screen().width / 2.0, mc.gui.screen().height / 2.0, 0, -50);
        });
        for (int i = 0; i < 2; i++) {
            ctx.waitTicks(4);
            check(ctx.computeOnClient(mc -> {
                AbstractWidget row = named(mc.gui.screen(), "Delete");
                return mc.gui.screen().mouseClicked(mouse(row.getX() + 20, row.getY() + 5), false);
            }), "the mouse is on Delete");
        }
        check(!ctx.computeOnClient(mc -> TactileClient.config().profile).equals(next), "two clicks with the mouse delete too");
    }

    private void startupTuneAtLaunch() throws Exception {
        var reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.runOnClient(mc -> TactileClient.haptics().connected());
        GripMixer mixer = attachMixer();
        boolean early = mixer.voiceCount() > 0;
        ctx.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
        ctx.waitTicks(20);
        check(!early && mixer.voiceCount() > 0, "a controller that is on before the game has loaded gets its tune once it has");
    }
}

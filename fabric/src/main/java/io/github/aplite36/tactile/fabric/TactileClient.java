package io.github.aplite36.tactile.fabric;

import io.github.aplite36.tactile.core.input.Control;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Commands;
import io.github.aplite36.tactile.core.device.ControllerService;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.hid.Hid4javaBackend;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.input.GameplayController;
import io.github.aplite36.tactile.core.platform.MacInputMonitoring;
import io.github.aplite36.tactile.core.platform.SteamClient;
import io.github.aplite36.tactile.core.screen.ScreenController;
import io.github.aplite36.tactile.fabric.compat.GameInput;
import io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
import io.github.aplite36.tactile.fabric.gui.FirstRunScreen;
import io.github.aplite36.tactile.fabric.gui.PermissionScreen;
import io.github.aplite36.tactile.fabric.gui.QuickMenuScreen;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import io.github.aplite36.tactile.fabric.mixin.OptionsSubScreenAccessor;
import io.github.aplite36.tactile.fabric.loader.Loader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.Map;
import java.util.WeakHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TactileClient {
    static final Logger LOG = LoggerFactory.getLogger("tactile");
    public static final java.net.URI ISSUES_URL = java.net.URI.create("https://github.com/Aplite36/tactile/issues");

    public static String version() {
        return loader.modVersion();
    }

    public static Loader loader() {
        return loader;
    }

    private static Loader loader;
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(5000L);
    /** Its own, so the controller connecting a moment later doesn't take its place. */
    private static final SystemToast.SystemToastId RESTORED_TOAST = new SystemToast.SystemToastId(8000L);

    private static ControllerService service;
    private static GameplayController controller;
    private static FabricGameBridge gameBridge;
    private static FabricHaptics haptics;
    private static ScreenController screens;
    private static FabricScreenBridge bridge;
    /** Where the controller left the cursor on each open screen, to restore it on return. */
    private static final Map<Screen, double[]> cursorByScreen = new WeakHashMap<>();
    private static long screenChangedMs;
    private static TactileConfig config;
    private static Screen lastScreen;
    /** A screen Tactile still has to select something on, until that's done or the player does something else. */
    private static Screen toSelectOn;
    /** The credits that A is speeding up, or null. */
    private static WinScreen sped;
    /** How many ticks a spectator has been shown how to open their menu, and whether they have opened it. */
    private static int spectatorHintTicks;
    private static boolean spectatorMenuUsed;
    private static int wasDown;
    private static final io.github.aplite36.tactile.core.input.PressLatch presses = new io.github.aplite36.tactile.core.input.PressLatch();
    private static boolean shownSetupScreen;
    private static boolean controlify;
    /** True after the controller was used in a menu, until the real mouse moves. */
    private static boolean controllerOwnsCursor;
    private static final io.github.aplite36.tactile.fabric.gui.ChatKeyboard keyboard = new io.github.aplite36.tactile.fabric.gui.ChatKeyboard();
    private static boolean keyboardShown, keyboardWanted;
    /** When a real key or mouse was last used, and the controller: its buttons, or anything on it. */
    private static long lastRealInputMs, lastControllerPressMs, lastControllerUseMs, lastSelectPressMs;
    /** A or the right pad has been down since a press on this screen. */
    private static boolean selecting;
    private static boolean triggersWereDown, padWasTouched;
    private static Object lastFocus;
    private static int frameWas;
    private static int guiWidth, guiHeight;
    /** Whether there was a controller to act on last frame: connected, with the game in front. */
    private static boolean hadState;
    private static final io.github.aplite36.tactile.core.input.PadClickFeel padFeel = new io.github.aplite36.tactile.core.input.PadClickFeel();
    private static ConfigStore store;
    private static ProfileStore profiles;
    private static volatile ControllerService.Status shownStatus;
    private static boolean askedPermission;
    /** Its own notice, up longer: there's more to read, and "connected" often shows at the same moment. */
    public static final SystemToast.SystemToastId STEAM_TOAST = new SystemToast.SystemToastId(12000L);
    private static final long STEAM_CHECK_MS = 60_000;
    private static java.util.function.BooleanSupplier steamRunning = SteamClient::running;
    private static java.util.concurrent.CompletableFuture<Boolean> steamCheck;
    private static long nextSteamCheckMs;
    private static boolean steamNoticeShown;
    /** A file couldn't be written. The player is told on the next tick. */
    static boolean saveFailed;
    /** The settings file was broken and the profile's copy took its place. The player is told once the game has loaded. */
    static boolean settingsRestored;
    private static int ticks;
    /** Set only by the automated in-game tests: replaces the real controller. */
    private static volatile ControllerState simulated;

    public static void start(Loader with) {
        loader = with;
        controlify = with.hasMod("controlify");
        io.github.aplite36.tactile.fabric.gui.ButtonHints.itemList = with.hasMod("roughlyenoughitems") || with.hasMod("jei");
        store = new ConfigStore(loader.configDir().resolve("tactile_controller.json"));
        profiles = new ProfileStore(loader.configDir().resolve("tactile_controller").resolve("profiles"));
        config = startingConfig(store, profiles);
        profiles.saveCurrent(config);

        service = new ControllerService(new Hid4javaBackend());
        haptics = new FabricHaptics(service);
        service.addListener(new ControllerService.Listener() {
            @Override
            public void onState(ControllerState state) {
                if (simulated == null) presses.sample(state, config.triggerThreshold);
            }

            @Override
            public void onStatus(ControllerService.Status status, ControllerService.Connection c) {
                LOG.info("Tactile: controller {}{}", status, c == null ? "" : " via " + c.type().label);
                if (status == ControllerService.Status.CONNECTED) {
                    // Listener runs on the controller thread: play on the game thread.
                    Minecraft.getInstance().execute(() -> haptics.connected());
                } else {
                    Minecraft.getInstance().execute(() -> haptics.stop());
                }
            }
        });
        service.start();

        loader.onPacksReload(() -> haptics.forgetSounds());
        loader.onTick(TactileClient::tick);
        loader.onStopping(() -> service.close());
        LOG.info("Tactile started");

        gameBridge = new FabricGameBridge(Minecraft.getInstance());
        controller = new GameplayController(gameBridge, config);
        bridge = new FabricScreenBridge(Minecraft.getInstance());
        screens = new ScreenController(bridge, config);
        loader.onScreenOpen(screen -> {
            if (screen instanceof ControlsScreen controls) addControlsButton(controls);
        });
        loader.onScreenDraw(TactileClient::drawOverScreen);
        loader.onHudDraw(g -> {
            if (hudHintsShown(Minecraft.getInstance())) {
                io.github.aplite36.tactile.fabric.gui.ButtonHints.drawForHud(g, g.guiWidth(), g.guiHeight());
            }
        });

        if (Boolean.getBoolean("tactile.auditMixins")) {
            // Development check: apply every mixin now instead of when its class first loads.
            loader.onStarted(() -> {
                org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
                LOG.info("Tactile: mixin audit passed");
            });
        }
    }

    private static void drawOverScreen(Screen s, GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        boolean typing = keyboardShown && s == lastScreen;
        boolean hints = hintsShown(s);
        //? if <1.21.9 {
        /*// Letters and items lie nearer than plain boxes here, and would show through the keyboard and the hints.
        if (typing || hints) g.nextStratum();
        *///?}
        if (typing) keyboard.draw(g, s);
        else if (controllerOwnsCursor && screens.pointerMode()) ControllerCursor.draw(g, mc);
        else if (controllerOwnsCursor && config.menus.stickPointer
                && s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
            ControllerCursor.drawStickPointer(g, mc, (frameWas & Button.A.bit) != 0);
        }
        if (hints) io.github.aplite36.tactile.fabric.gui.ButtonHints.drawForScreen(g, s);
    }

    private static TactileConfig startingConfig(ConfigStore store, ProfileStore profiles) {
        return store.load(profiles);
    }

    private static void tick(Minecraft mc) {
        if (haptics != null) haptics.tick(mc);
        // Settings screens edit the live config, so only pick up outside edits while playing.
        if (++ticks % 40 == 0 && mc.gui.screen() == null) {
            TactileConfig changed = store.reloadIfChanged();
            if (changed != null) setConfig(changed);
        }
        showStatusChanges(mc);
        if (service.status() == ControllerService.Status.CONNECTED) lookForSteam(mc);
        if (saveFailed && mc.gui.overlay() == null) {
            saveFailed = false;
            toast(Component.translatable("tactile_controller.save_failed"), Component.translatable("tactile_controller.save_failed.detail"));
        }
        if (settingsRestored && mc.gui.overlay() == null) {
            settingsRestored = false;
            SystemToast.addOrUpdate(mc.gui.toastManager(), RESTORED_TOAST,
                    Component.translatable("tactile_controller.settings_restored"), Component.translatable("tactile_controller.settings_restored.detail"));
        }
        showSetupScreens(mc);
        ControllerState s = currentState(mc);
        var sinceLastTick = presses.take();
        if (s == null) {
            controller.reset();
            TactileInput.clear();
            wasDown = -1; // whatever is down when it comes back was pressed for something else
            return;
        }
        int down = s.buttons() | (sinceLastTick.contains(io.github.aplite36.tactile.core.input.Control.STEAM) ? Button.STEAM.bit : 0);
        int pressed = down & ~wasDown;
        wasDown = down;
        boolean screenOpen = mc.gui.screen() != null;
        if (mc.player == null || mc.player.isDeadOrDying()) controller.forgetSneak();
        if (mc.player == null || !mc.player.isSpectator()) spectatorHintTicks = 0;
        else if (spectatorMenuOpen(mc)) spectatorMenuUsed = true;
        else if (spectatorHint(mc) && hudHintsShown(mc)) spectatorHintTicks++;
        controller.setReportRate(service.rateHz());
        controller.tick(s, Util.getMillis(), sinceLastTick);
        // With no screen open the Steam button goes through the normal bindings instead. Checked
        // after the gameplay tick so closing the menu doesn't count as a fresh in-game press.
        boolean finding = mc.gui.screen() instanceof TactileControlsScreen controls && controls.ownsSteam();
        if (screenOpen && !finding && (pressed & Button.STEAM.bit) != 0) toggleQuickMenu();
    }

    private static void setConfig(TactileConfig c) {
        config = c;
        controller.setConfig(c);
        screens.setConfig(c);
    }

    /** The notice about Controlify, first run and the macOS permission screen, shown once each on the title screen. */
    private static void showSetupScreens(Minecraft mc) {
        if (!(mc.gui.screen() instanceof TitleScreen title)) return;
        if (controlify && !config.controlifyNoticeShown) {
            config.controlifyNoticeShown = true;
            saveConfig();
            mc.gui.setScreen(new net.minecraft.client.gui.screens.AlertScreen(() -> mc.gui.setScreen(title),
                    Component.translatable("tactile_controller.controlify.title"), Component.translatable("tactile_controller.controlify.text")));
            return;
        }
        if (shownSetupScreen) return;
        ControllerService.Status st = service.status();
        if (st == ControllerService.Status.NEEDS_PERMISSION && MacInputMonitoring.isMac()) {
            shownSetupScreen = true;
            askedPermission = true;
            mc.gui.setScreen(new PermissionScreen(title));
        } else if (st == ControllerService.Status.CONNECTED && !config.firstRunDone) {
            shownSetupScreen = true;
            mc.gui.setScreen(new FirstRunScreen(title));
        }
    }

    /**
     * Screens the game can't put aside and come back to: a sign is finished the moment it's covered,
     * and the others are built again from nothing, without what was typed. Those are kept as they are
     * while the quick menu, or a page opened from it, is over them.
     */
    private static boolean losesText(Screen s) {
        return s instanceof net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen
                || s instanceof net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen
                || s instanceof net.minecraft.client.gui.screens.inventory.AnvilScreen
                || s instanceof net.minecraft.client.gui.screens.inventory.StructureBlockEditScreen
                //? if >=1.21.5
                || s instanceof net.minecraft.client.gui.screens.inventory.TestBlockEditScreen
                || s instanceof net.minecraft.client.gui.screens.inventory.JigsawBlockEditScreen;
    }

    /** The screen being kept under the quick menu, or null. */
    private static Screen covered;
    private static net.minecraft.client.gui.ComponentPath coveredFocus;

    /** Whether a screen is only covered, so the game mustn't finish it. */
    public static boolean isCovered(Screen s) {
        return s != null && s == covered;
    }

    /** A covered screen is about to be shown again. Returns true if it's to be left just as it was. */
    public static boolean uncover(Screen s, int width, int height) {
        if (!isCovered(s)) return false;
        var focus = coveredFocus;
        covered = null;
        coveredFocus = null;
        //? if >=1.21.9 {
        if (s.width != width || s.height != height) s.resize(width, height);
        //?} else
        /*if (s.width != width || s.height != height) ((Screen) s).resize(Minecraft.getInstance(), width, height);*/
        if (focus != null) focus.applyFocus(true);
        Minecraft.getInstance().setLastInputType(net.minecraft.client.InputType.KEYBOARD_ARROW); // shows what's selected
        return true;
    }

    /** Something else took over while a screen was covered, such as dying: finish it after all. */
    private static void dropCovered(Screen now) {
        if (covered == null || now == covered || now != null && (now.getClass().getName().startsWith("io.github.aplite36.tactile.")
                || now instanceof net.minecraft.client.gui.screens.ConfirmLinkScreen)) return;
        Screen gone = covered;
        covered = null;
        coveredFocus = null;
        gone.removed();
    }

    /** Opens the quick menu over whatever is showing, or closes it if it's already open. */
    public static void toggleQuickMenu() {
        Minecraft mc = Minecraft.getInstance();
        Screen current = mc.gui.screen();
        if (current instanceof QuickMenuScreen q) {
            q.onClose();
        } else {
            if (losesText(current)) {
                covered = current;
                coveredFocus = current.getCurrentFocusPath();
            }
            mc.gui.setScreen(new QuickMenuScreen(current));
        }
    }

    /** The game keeps a screen's list when the screen comes back or changes size: one button is enough. */
    private static final java.util.Set<Object> listsWithButton = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    private static void addControlsButton(ControlsScreen screen) {
        var list = ((OptionsSubScreenAccessor) screen).tactile$list();
        if (list == null || !listsWithButton.add(list)) return;
        list.addSmall(net.minecraft.client.gui.components.Button.builder(
                Component.translatable("tactile_controller.controls_button"),
                b -> Minecraft.getInstance().gui.setScreen(new SettingsScreen(screen))).build(), null);
    }

    private static final int SENSOR_BITS = Button.L_PAD_TOUCH.bit | Button.R_PAD_TOUCH.bit | Button.L_STICK_TOUCH.bit
            | Button.R_STICK_TOUCH.bit | Button.L_GRIP.bit | Button.R_GRIP.bit;

    /** A key came from a real keyboard: hide the on-screen one and the button hints until the controller is used again. */
    public static void realKeyboardInput() {
        if (io.github.aplite36.tactile.fabric.gui.ChatKeyboard.sending) return;
        lastRealInputMs = Util.getMillis();
        keyboardWanted = false;
        controllerOwnsCursor = false;
    }

    /** A real mouse button was pressed. */
    public static void realMouseButton() {
        if (!FabricScreenBridge.synthetic) lastRealInputMs = Util.getMillis();
    }

    /** A light tap for a key typed with a button on the on-screen keyboard. */
    public static void keyTap() {
        if (haptics != null && service.status() == ControllerService.Status.CONNECTED) haptics.keyTap();
    }

    /** Whether the controller was used more recently than the real mouse and keyboard. */
    private static boolean controllerInUse(Minecraft mc) {
        return currentState(mc) != null && lastControllerUseMs > 0 && lastControllerUseMs >= lastRealInputMs;
    }

    /** Whether a button on the controller was the last thing pressed: it opened the screen that just opened. */
    private static boolean pressedLast() {
        return lastControllerPressMs > 0 && lastControllerPressMs >= lastRealInputMs;
    }

    /** Past any drift: a stick someone is pushing. */
    private static final double STICK_IN_USE = 0.5;

    private static void noticeUse(ControllerState s, boolean pressed, long nowMs) {
        boolean triggers = s != null && (Control.LT.isDown(s, config.triggerThreshold)
                || Control.RT.isDown(s, config.triggerThreshold));
        if (pressed || triggers && !triggersWereDown) lastControllerPressMs = lastControllerUseMs = nowMs;
        triggersWereDown = triggers;
        if (s != null && Math.max(Math.hypot(s.leftStickX(), s.leftStickY()),
                Math.hypot(s.rightStickX(), s.rightStickY())) > STICK_IN_USE) lastControllerUseMs = nowMs;
        boolean pad = s != null && s.pressed(Button.R_PAD_TOUCH);
        if (pad && !padWasTouched) lastControllerUseMs = nowMs;
        padWasTouched = pad;
    }

    /** The name of the button that does what a key does, or null if none does or the keyboard is in use. */
    public static Component buttonForKey(String key) {
        // The single-player server reads messages on its own thread: leave those alone.
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return null;
        if (config == null || service == null || !controllerInUse(Minecraft.getInstance())) return null;
        String action = BUILT_IN.get(key);
        for (var c : io.github.aplite36.tactile.core.input.Control.values()) {
            String id = config.action(c);
            if (id.equals(action) || id.equals(io.github.aplite36.tactile.core.input.Action.key(key))) {
                return Component.literal(io.github.aplite36.tactile.fabric.gui.TactileControlsScreen.cap(c));
            }
        }
        return null;
    }

    /** Minecraft's keys that Tactile has an action of its own for. */
    private static final java.util.Map<String, String> BUILT_IN = new java.util.HashMap<>();

    static {
        var in = BUILT_IN;
        in.put("key.jump", io.github.aplite36.tactile.core.input.Action.JUMP.id());
        in.put("key.sneak", io.github.aplite36.tactile.core.input.Action.SNEAK.id());
        in.put("key.sprint", io.github.aplite36.tactile.core.input.Action.SPRINT.id());
        in.put("key.attack", io.github.aplite36.tactile.core.input.Action.ATTACK.id());
        in.put("key.use", io.github.aplite36.tactile.core.input.Action.USE.id());
        in.put("key.pickItem", io.github.aplite36.tactile.core.input.Action.PICK_BLOCK.id());
        in.put("key.drop", io.github.aplite36.tactile.core.input.Action.DROP.id());
        in.put("key.swapOffhand", io.github.aplite36.tactile.core.input.Action.SWAP_OFFHAND.id());
        in.put("key.inventory", io.github.aplite36.tactile.core.input.Action.INVENTORY.id());
        in.put("key.chat", io.github.aplite36.tactile.core.input.Action.CHAT.id());
        in.put("key.playerlist", io.github.aplite36.tactile.core.input.Action.PLAYER_LIST.id());
        in.put("key.togglePerspective", io.github.aplite36.tactile.core.input.Action.PERSPECTIVE.id());
    }

    /** The button that puts an item in a bundle. */
    public static final String BUNDLE_BUTTON =
            //? if >=1.21.9 {
            "a";
            //?} else
            /*"x";*/

    /** Lines about WASD and the mouse, put in terms of the controller while it's in use. */
    public static Component mouseText(Component text) {
        if (text == null || !(text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t)
                || !controllerInUse(Minecraft.getInstance())) return text;
        return switch (t.getKey()) {
            case "tutorial.move.title" -> Component.translatable("tactile_controller.tutorial.move");
            case "tutorial.look.description" -> Component.translatable("tactile_controller.tutorial.look");
            case "tutorial.bundleInsert.description" -> Component.translatable("tactile_controller.tutorial.bundle", BUNDLE_BUTTON.toUpperCase(java.util.Locale.ROOT));
            case "gui.recipebook.moreRecipes", "gui.recipebook.moreRecipes.keyboard",
                 "narration.recipe.usage.more", "narration.recipe.usage.more.keyboard" -> Component.translatable("tactile_controller.recipes.more");
            default -> text;
        };
    }

    /** The button picture that goes with {@link #tutorialText}, or null for Minecraft's own. */
    public static net.minecraft.resources.Identifier tutorialPicture(
            net.minecraft.client.gui.components.toasts.TutorialToast.Icons icon) {
        if (!controllerInUse(Minecraft.getInstance())) return null;
        String button = switch (icon) {
            case MOVEMENT_KEYS -> "lstick";
            case MOUSE -> "rstick";
            case RIGHT_CLICK -> BUNDLE_BUTTON;
            default -> null;
        };
        return button == null ? null : io.github.aplite36.tactile.fabric.gui.ButtonHints.icon(button);
    }

    /** Whether L1 and R1 change tabs on the open screen. */
    public static boolean hasTabs() {
        return bridge.hasTabs();
    }

    /** The left edge of the leftmost thing to press on a container screen, such as its recipe book. */
    public static int leftmostWidget() {
        return bridge.slots().stream().mapToInt(io.github.aplite36.tactile.core.screen.ScreenBridge.Slot::x)
                .min().orElse(Integer.MAX_VALUE);
    }

    /** For tests: act as if Controlify was installed, or not. */
    public static void testControlify(boolean installed) {
        controlify = installed;
    }

    /** For tests: puts the menu cursor somewhere, as the controller would. */
    public static void testMoveCursor(double x, double y) {
        bridge.moveCursor(x, y);
        controllerOwnsCursor = true;
    }

    /** How far chat moves up, in GUI pixels: above the docked keyboard, or above the in-game hints it would run into. */
    public static float chatLift() {
        Minecraft mc = Minecraft.getInstance();
        if (keyboardShown && mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen) {
            return keyboard.height() + 4;
        }
        int width = mc.getWindow().getGuiScaledWidth();
        if (hudHintsShown(mc) && (config.menus.hudHintsSide == TactileConfig.HintSide.LEFT
                || width - io.github.aplite36.tactile.fabric.gui.ButtonHints.hudWidth(width) < chatRight(mc))) {
            // Chat's bottom line sits about 40 px above the bottom of the screen.
            int reach = io.github.aplite36.tactile.fabric.gui.ButtonHints.hudHeight(width);
            return Math.max(0, reach + 2 - CHAT_BOTTOM);
        }
        return 0;
    }

    //? if <26.4 {
    /*/^* How far to move an open sign up to clear the on-screen keyboard. ^/
    public static int signLift() {
        return keyboardShown ? keyboard.signLift(Minecraft.getInstance().gui.screen()) : 0;
    }
    *///?}

    /** The top of the highest chat line that shows whole once chat has moved up, counted before the move. */
    public static int chatTop(Minecraft mc) {
        double scale = mc.options.chatScale().get(), line = (int) (9 * (mc.options.chatLineSpacing().get() + 1)) * scale;
        double bottom = Math.floor((mc.getWindow().getGuiScaledHeight() - CHAT_BOTTOM) / scale) * scale - chatLift();
        return (int) Math.ceil(bottom % line + chatLift());
    }

    private static final int CHAT_BOTTOM = 40;

    /** Where chat's background ends: 4 px in from the edge, and 8 px past its text. */
    private static int chatRight(Minecraft mc) {
        return net.minecraft.client.gui.components.ChatComponent.getWidth(mc.options.chatWidth().get()) + 12;
    }

    /** Whether the menu button hints are drawn on this screen. In chat they would cover what's being typed. */
    public static boolean hintsShown(Screen screen) {
        return controllerOwnsCursor && config.menus.buttonHints && !keyboardShown
                && !(screen instanceof net.minecraft.client.gui.screens.ChatScreen)
                && !io.github.aplite36.tactile.fabric.gui.ButtonHints.ownScreen(screen);
    }

    /** Whether the in-game button hints are on screen right now. */
    public static boolean hudHintsShown(Minecraft mc) {
        boolean on = config.menus.hudHints || (config.menus.buttonHints && (spectatorMenuOpen(mc) || spectatorHint(mc)));
        return on && mc.gui.screen() == null && currentState(mc) != null
                && lastControllerUseMs >= lastRealInputMs;
    }

    /** How long a new spectator is told about their menu: 15 seconds. */
    private static final int SPECTATOR_HINT_TICKS = 300;

    /** Whether to tell a spectator how to open their menu: at first, until they have once. */
    private static boolean spectatorHint(Minecraft mc) {
        return mc.player != null && mc.player.isSpectator() && !spectatorMenuUsed && spectatorHintTicks < SPECTATOR_HINT_TICKS;
    }

    /** Whether the spectator's menu is open, where the hotbar is for everyone else. */
    public static boolean spectatorMenuOpen(Minecraft mc) {
        return mc.player != null && mc.player.isSpectator() && mc.gui.hud.getSpectatorGui().isMenuActive();
    }

    /** The on-screen keyboard's keys: for tests. */
    public static io.github.aplite36.tactile.core.screen.OnScreenKeyboard keyboardKeys() {
        return keyboard.keys();
    }

    /** Whether the on-screen keyboard is up: for tests. */
    public static boolean keyboardShown() {
        return keyboardShown;
    }

    /** Top and bottom of the on-screen keyboard: for tests. */
    public static int[] keyboardRows() {
        return keyboard.drawnRows();
    }

    /** Whether the controller has the menu pointer, rather than the mouse: for tests. */
    public static boolean controllerHasPointer() {
        return controllerOwnsCursor;
    }

    static void controllerActive() {
        controllerOwnsCursor = true;
    }

    /**
     * The real mouse moved: show its pointer and hide the controller's. It takes over from wherever the
     * person moved it. Pulling the pointer back to the controller's spot felt like the game fighting the mouse.
     */
    public static void mouseMoved() {
        if (FabricScreenBridge.synthetic) return;
        controllerOwnsCursor = false;
        // The game moves the pointer itself as a screen opens or closes.
        long nowMs = Util.getMillis();
        if (nowMs - screenChangedMs >= 150) lastRealInputMs = nowMs;
    }

    /** How far the real mouse has to go to take over from the controller, in window pixels. */
    private static final double MOUSE_BUMP = 12;
    private static double mouseX = Double.NaN, mouseY, mouseFromX, mouseFromY;
    private static long mouseMovedMs;
    private static boolean mouseWasGrabbed, controllerHadCursor;

    /**
     * Whether the real mouse has only been bumped while the controller is in use. Counts how far it got
     * since it last lay still, so a slow move still takes over. While playing, dx and dy are what counts.
     */
    public static boolean onlyBumped(double x, double y, double dx, double dy, boolean grabbed) {
        if (FabricScreenBridge.synthetic) return false;
        long nowMs = Util.getMillis();
        boolean changed = grabbed != mouseWasGrabbed;
        boolean start = nowMs - mouseMovedMs > 300 || changed || controllerOwnsCursor && !controllerHadCursor;
        mouseMovedMs = nowMs;
        mouseWasGrabbed = grabbed;
        controllerHadCursor = controllerOwnsCursor;
        if (grabbed) {
            if (start) mouseX = mouseY = mouseFromX = mouseFromY = 0;
            mouseX += dx;
            mouseY += dy;
        } else {
            if (Double.isNaN(mouseX) || changed) { // where it was before isn't known
                mouseX = x;
                mouseY = y;
            }
            if (start) {
                mouseFromX = mouseX;
                mouseFromY = mouseY;
            }
            mouseX = x;
            mouseY = y;
        }
        boolean far = Math.hypot(mouseX - mouseFromX, mouseY - mouseFromY) >= MOUSE_BUMP;
        if (far) controllerHadCursor = false; // once the controller is back, count from here again
        if (grabbed) return !far && controllerInUse(Minecraft.getInstance());
        return !far && controllerOwnsCursor;
    }

    /**
     * Opening a screen warps the system pointer to the middle, and that can arrive a moment
     * later as a mouse move. While the controller is in charge, drop it, or it would undo the
     * selection and hand the cursor to the mouse.
     */
    public static boolean ignoreMouseMove() {
        return controllerOwnsCursor && !FabricScreenBridge.synthetic
                && Util.getMillis() - screenChangedMs < 150;
    }

    /**
     * Hides the system pointer while the controller is in charge of a menu, and shows it again
     * once the real mouse or keyboard is used. Checked every frame because the game shows the pointer itself
     * whenever a screen opens.
     */
    private static void syncSystemCursor(Minecraft mc) {
        boolean visible = GameInput.pointerVisible();
        if (controllerOwnsCursor && visible) {
            GameInput.hidePointer();
        } else if (!controllerOwnsCursor && !visible) {
            GameInput.showPointer();
        }
    }

    /** A short sample of the haptics at the current strength, for the preview buttons. */
    public static void previewHaptics() {
        if (haptics != null) haptics.preview();
    }

    /** Plays an effect group's sample, for its settings. */
    public static void previewGroup(String group) {
        if (haptics != null) haptics.preview(group);
    }

    /** How the controller is connected, or null when it isn't. */
    public static io.github.aplite36.tactile.core.device.ConnectionType connectionType() {
        return haptics == null ? null : haptics.connectionType();
    }

    /** For settings: Wireless puck, USB cable, Bluetooth or Not connected. */
    public static Component connectionText() {
        return connectionText(connectionType());
    }

    public static Component connectionText(io.github.aplite36.tactile.core.device.ConnectionType type) {
        return Component.translatable("tactile_controller.connection." + (type == null ? "none" : type.name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** For settings: which grip stream format is in use. */
    public static Component gripFormatText() {
        var type = connectionType();
        if (type == null) return Component.translatable("tactile_controller.grip_format.none");
        var f = haptics.format();
        if (f == null) return Component.translatable(type == io.github.aplite36.tactile.core.device.ConnectionType.BLUETOOTH
                ? "tactile_controller.grip_format.pulses" : "tactile_controller.grip_format.none");
        return Component.translatable("tactile_controller.grip_format." + f.name().toLowerCase(java.util.Locale.ROOT));
    }

    public static FabricHaptics haptics() {
        return haptics;
    }

    /** Every sound the game plays (from the sound mixin). */
    public static void onSound(net.minecraft.client.resources.sounds.SoundInstance sound) {
        if (haptics == null || config == null) return;
        try {
            haptics.onSound(sound);
        } catch (RuntimeException e) {
            // A haptic effect must never stop a sound, or the game.
            LOG.debug("Tactile: haptics skipped a sound", e);
        }
    }

    public static TactileConfig config() {
        return config;
    }

    public static void saveConfig() {
        config.repair();
        store.save(config);
        profiles.saveCurrent(config);
    }

    /** Whether a save just went wrong, so a page doesn't blame something else. */
    public static boolean saveFailed() {
        return saveFailed;
    }

    public static ProfileStore profiles() {
        return profiles;
    }

    /** Makes a profile the one in use: it becomes config/tactile_controller.json and drives everything. */
    public static void useProfile(TactileConfig c) {
        if (c == null) return;
        setConfig(c);
        saveConfig();
    }

    /** Steps to the next or previous profile, as LB/RB do in the quick menu. */
    public static void cycleProfile(int direction) {
        java.util.List<String> names = profiles.names(config);
        if (names.size() < 2) {
            slotTick();
            return;
        }
        int i = Math.max(0, names.indexOf(config.profile));
        String next = names.get(Math.floorMod(i + direction, names.size()));
        useProfile(profiles.load(config, next));
        slotTick();
    }

    public static ControllerService service() {
        return service;
    }

    /** What the controller is doing right now, for pictures; neutral when nothing is connected. */
    public static ControllerState liveState() {
        ControllerState s = currentState(Minecraft.getInstance());
        return s == null ? ControllerState.NEUTRAL : s;
    }

    /** Whether a container screen has something to press here that isn't a slot, such as a recipe or a tab. */
    public static boolean pointsAtWidget(double x, double y) {
        for (var slot : bridge.slots()) if (!slot.item() && slot.contains(x, y)) return true;
        return false;
    }

    /** Whether the open screen has nothing to select, only things to click. */
    public static boolean pointerOnly() {
        return bridge.pointerOnly();
    }

    /** For tests: the middle of each thing to press in a container screen that isn't a slot. */
    public static java.util.List<double[]> testWidgets() {
        return bridge.slots().stream().filter(w -> !w.item()).map(w -> new double[]{w.centerX(), w.centerY()}).toList();
    }

    /** A short tick on the right pad, as the cursor reaches a new slot or a setting changes. */
    public static void slotTick() {
        if (config == null || !config.haptics.slotTicks || haptics == null) return;
        haptics.slotTick();
    }

    /** A soft tick as a thumb moves onto another key, on that thumb's side: -1 left, 1 right, 0 both. */
    public static void keyTick(int side) {
        if (config == null || !config.haptics.slotTicks || haptics == null) return;
        haptics.keyTick(side);
    }

    /** The state to act on, or null when there's no controller or the game isn't focused. */
    private static ControllerState currentState(Minecraft mc) {
        ControllerState sim = simulated;
        if (sim != null) return sim;
        if (service.status() != ControllerService.Status.CONNECTED || !mc.isWindowActive()) return null;
        return service.state();
    }

    /** For automated tests only: act as if the controller sent this state. Null goes back to the real one. */
    public static void simulate(ControllerState state) {
        simulated = state;
        if (state != null) presses.sample(state, config.triggerThreshold);
    }

    /** Runs an action once, as a button bound to it would: used by the radial menu. */
    public static void runAction(String id) {
        if (gameBridge != null) gameBridge.press(id);
    }

    /** Re-zeroes the gyro; says how it went in a notification. */
    public static void calibrateGyro() {
        if (controller == null) return;
        notify(Component.translatable("tactile_controller.gyro.calibrating"), Component.translatable("tactile_controller.gyro.calibrating.hint"));
        controller.calibrateGyro(Util.getMillis(), ok -> {
            notify(Component.translatable(ok ? "tactile_controller.gyro.calibrated" : "tactile_controller.gyro.calibrate_failed"),
                    Component.translatable(ok ? "tactile_controller.gyro.calibrated.hint" : "tactile_controller.gyro.calibrate_failed.hint"));
            saveConfig();
        });
    }

    /** What the gyro is doing right now, for the Gyro settings. */
    public static Component gyroStatus() {
        ControllerState s = currentState(Minecraft.getInstance());
        if (!config.gyro.enabled) return Component.translatable("tactile_controller.gyro.status.off");
        if (s == null) return Component.translatable("tactile_controller.gyro.status.no_controller");
        if (controller.gyroCalibrating()) return Component.translatable("tactile_controller.gyro.calibrating");
        if (controller.gyroActive(s)) return Component.translatable("tactile_controller.gyro.status.aiming");
        return Component.translatable("tactile_controller.gyro.status.waiting." + config.gyro.mode.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Called every rendered frame: drives the menu cursor when a screen is open, else the camera. */
    public static void frame(double dtSeconds, boolean mouseGrabbed) {
        Minecraft mc = Minecraft.getInstance();
        dropCovered(mc.gui.screen());
        if (controller == null) return;
        ControllerState s = currentState(mc);
        Screen screen = mc.gui.screen();
        if (s == null) controllerOwnsCursor = false; // gone: give the mouse its pointer back
        if (s == null) padFeel.reset();
        else if (haptics != null && config.trackpads.clickFeel) padFeel.frame(s, config.trackpads.lightPress, (event, right) -> {
            // No click feel for a brush of the right pad that is being ignored.
            if (!right || screen != null || !controller.rightPadIgnored()) haptics.padFeel(event, right);
        });
        boolean back = s != null && !hadState;
        hadState = s != null;
        if (back) frameWas = s.buttons();
        int framePressed = s == null ? 0 : s.buttons() & ~frameWas & ~SENSOR_BITS;
        frameWas = s == null ? 0 : s.buttons();
        long nowMs = Util.getMillis();
        noticeUse(s, framePressed != 0, nowMs);
        // A press on the on-screen keyboard types a key: it isn't picking a text box.
        if (!keyboardShown && (framePressed & (Button.A.bit | Button.R_PAD_CLICK.bit)) != 0) selecting = true;
        if (selecting) {
            // Some text boxes are only picked as the button comes up.
            lastSelectPressMs = nowMs;
            selecting = (frameWas & (Button.A.bit | Button.R_PAD_CLICK.bit)) != 0;
        }
        if (sped != null && (screen != sped || (frameWas & Button.A.bit) == 0)) {
            io.github.aplite36.tactile.fabric.compat.GameInput.holdSpace(sped, false);
            sped = null;
        } else if (screen instanceof WinScreen credits && (framePressed & Button.A.bit) != 0) {
            sped = credits;
            io.github.aplite36.tactile.fabric.compat.GameInput.holdSpace(sped, true);
        }
        if (screen != lastScreen) {
            // Chat and signs bring the keyboard up when opened from the controller (not by T on a
            // real keyboard). Other screens wait for a text box to be picked.
            keyboardWanted = io.github.aplite36.tactile.fabric.gui.ChatKeyboard.opensByItself(screen)
                    && pressedLast();
            lastFocus = io.github.aplite36.tactile.fabric.gui.ChatKeyboard.focused(screen);
            lastScreen = screen;
            screenChangedMs = Util.getMillis();
            selecting = false;
            screens.releaseButtons();
            // A server can open one at any time (a kick, a dialog), long after the last press.
            boolean byController = screen != null && controllerInUse(mc);
            if (byController) controllerOwnsCursor = true;
            toSelectOn = byController && screen instanceof SelectWorldScreen || screen instanceof AccessibilityOnboardingScreen ? screen : null;
            if (screen != null && controllerOwnsCursor) placeCursorOnNewScreen(screen);
            if (s != null) {
                screens.reset(s);
                if (byController) screens.startSelected();
                if (byController && screen instanceof net.minecraft.client.gui.screens.InBedChatScreen) {
                    // Chat has the focus here, and getting up is what most people want.
                    selectFirstButton(screen);
                }
            }
        } else if (screen != null && controllerOwnsCursor && (bridge.width() != guiWidth || bridge.height() != guiHeight)) {
            keepCursorAfterResize(screen);
        }
        guiWidth = bridge.width();
        guiHeight = bridge.height();
        if (back && screen != null) {
            screens.reset(s);
            keyboard.reset(s);
        }
        if (screen != null) {
            Object focus = io.github.aplite36.tactile.fabric.gui.ChatKeyboard.focused(screen);
            // A press since this screen opened: the one that opened it doesn't count.
            boolean picked = nowMs - lastSelectPressMs < 400 && lastSelectPressMs > screenChangedMs;
            if (picked && io.github.aplite36.tactile.fabric.gui.ChatKeyboard.wants(screen)
                    && (focus != lastFocus || !keyboardShown)) keyboardWanted = true;
            // Back in chat or a sign after typing on a real keyboard: any controller press brings it back.
            if (framePressed != 0 && io.github.aplite36.tactile.fabric.gui.ChatKeyboard.opensByItself(screen)) {
                // Menu is for when the typing is done: it needs no keyboard.
                if (!keyboardWanted && config.menus.onScreenKeyboard && Button.MENU.in(framePressed)) {
                    screens.reset(s);
                    keyboard.finish(screen);
                    return;
                }
                keyboardWanted = true;
            }
            lastFocus = focus;
        }
        if (keyboard.takeDismissed()) {
            keyboardWanted = false;
            selecting = false;
            lastSelectPressMs = 0; // the press that opened it is used up, however quickly it's closed
        }
        boolean typing = screen != null && s != null && keyboardWanted && config.menus.onScreenKeyboard
                && io.github.aplite36.tactile.fabric.gui.ChatKeyboard.wants(screen);
        if (typing && !keyboardShown) keyboard.reset(s);
        if (!typing && keyboardShown && s != null) {
            screens.reset(s); // B on the keyboard mustn't also go back
            if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) screens.keepPointer();
        }
        keyboardShown = typing;
        keyboard.fitSuggestions(screen, typing);
        if (s != null && screen instanceof net.minecraft.client.gui.screens.DeathScreen && screen.getFocused() == null
                && controllerInUse(mc) && screen.children().stream().anyMatch(w ->
                w instanceof net.minecraft.client.gui.components.AbstractWidget b && b.active)) {
            // Its buttons only wake up after a second, too late to be selected as the screen opened.
            screens.selectFirst();
        }
        if (toSelectOn != null && (framePressed != 0 || lastRealInputMs > screenChangedMs)) toSelectOn = null;
        if (toSelectOn != null && s != null) {
            if (screen instanceof AccessibilityOnboardingScreen) {
                toSelectOn = null;
                controllerActive();
                bridge.clearHover();
                selectFirstButton(screen);
            } else if (screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox && worldsListed(screen)) {
                // The search box has the focus until the worlds are found, a moment after the screen opens.
                toSelectOn = null;
                screens.selectFirst();
            }
        }
        if (screen != null) {
            if (typing) {
                screens.releaseButtons();
                if (framePressed != 0) controllerOwnsCursor = true;
                keyboard.frame(screen, s);
            } else if (s != null && screen instanceof io.github.aplite36.tactile.fabric.gui.RadialMenuScreen radial) {
                screens.releaseButtons();
                radial.controllerFrame(s);
            } else if (s != null && screen instanceof TactileControlsScreen controls && controls.isListening()) {
                // Picking a button by pressing it: every press goes to the screen, not the menu controls.
                screens.releaseButtons();
                controls.listenFrame(s);
                if (!controls.isListening()) screens.reset(s);
            } else if (s != null && screen instanceof KeyBindsScreen keyBinds && keyBinds.selectedKey != null) {
                // Waiting for a key: a controller button calls it off. Passed on, B would wipe the
                // key's setting, and A, the D-pad or a stick would set it to Enter or an arrow key.
                if (framePressed != 0) {
                    keyBinds.selectedKey = null;
                    keyBinds.refreshKeybindLabels();
                }
                screens.reset(s);
            } else if (s != null) {
                screens.frame(s, dtSeconds, Util.getMillis());
                if (controllerOwnsCursor) cursorByScreen.put(screen, new double[]{bridge.cursorX(), bridge.cursorY()});
            } else {
                screens.releaseButtons();
            }
            syncSystemCursor(mc);
        } else if (s != null && mouseGrabbed && mc.player != null) {
            controller.frame(s, dtSeconds);
        }
    }

    private static void selectFirstButton(Screen screen) {
        Minecraft.getInstance().setLastInputType(net.minecraft.client.InputType.KEYBOARD_ARROW); // shows it's selected
        screen.children().stream().filter(c -> c instanceof net.minecraft.client.gui.components.AbstractButton b && b.active)
                .findFirst().ifPresent(screen::setFocused);
    }

    private static boolean worldsListed(Screen screen) {
        return screen.children().stream().anyMatch(c -> c instanceof WorldSelectionList list
                && !list.children().isEmpty() && list.children().getFirst() instanceof WorldSelectionList.WorldListEntry);
    }

    /**
     * Opening a screen moves the game's mouse to the system pointer, which the controller
     * doesn't move. Put it back where the controller left it on this screen, or, on a new
     * menu, somewhere it doesn't hover a button the selection isn't on.
     */
    private static void placeCursorOnNewScreen(Screen screen) {
        double[] p = cursorByScreen.get(screen);
        if (p != null && p[0] >= 0 && p[1] >= 0) {
            bridge.moveCursor(p[0], p[1]);
        } else if (p != null || bridge.slots().isEmpty()) {
            bridge.clearHover();
        }
    }

    /**
     * Resizing also moves the game's mouse to the system pointer. Menus stay centred, so keep the
     * controller's cursor as far from the middle as it was, if there's still room.
     */
    private static void keepCursorAfterResize(Screen screen) {
        double[] p = cursorByScreen.get(screen);
        screenChangedMs = Util.getMillis();
        // None yet if the on-screen keyboard has been up since this opened.
        if (p == null || p[0] < 0 || p[1] < 0) bridge.clearHover();
        else bridge.moveCursor(Math.clamp(p[0] + (bridge.width() - guiWidth) / 2.0, 0, bridge.width() - 1),
                Math.clamp(p[1] + (bridge.height() - guiHeight) / 2.0, 0, bridge.height() - 1));
    }

    private static void showStatusChanges(Minecraft mc) {
        ControllerService.Status s = service.status();
        if (s == shownStatus || s == ControllerService.Status.STARTING) return;
        ControllerService.Status before = shownStatus;
        shownStatus = s;
        switch (s) {
            case CONNECTED -> toast(Component.translatable("tactile_controller.toast.connected"), status());
            case NO_CONTROLLER -> {
                if (before == ControllerService.Status.CONNECTED) {
                    toast(Component.translatable("tactile_controller.toast.disconnected"),
                            Component.translatable("tactile_controller.toast.disconnected.detail"));
                }
            }
            case NEEDS_PERMISSION -> {
                toast(Component.translatable("tactile_controller.toast.permission"),
                        Component.translatable("tactile_controller.toast.permission.detail"));
                // Off the title screen there's no permission screen, so ask macOS directly.
                if (!askedPermission && !(mc.gui.screen() instanceof TitleScreen)) {
                    askedPermission = true;
                    MacInputMonitoring.request();
                }
            }
            case BLOCKED -> toast(Component.translatable("tactile_controller.toast.permission"),
                    Component.translatable("tactile_controller.toast.blocked.detail"));
            case HID_UNAVAILABLE -> toast(Component.translatable("tactile_controller.toast.unavailable"),
                    Component.literal(String.valueOf(service.lastError())));
            default -> {
            }
        }
    }

    /** Says once per game start that Steam is running, which can start after the controller connects. */
    private static void lookForSteam(Minecraft mc) {
        if (steamNoticeShown || mc.gui.overlay() != null) return;
        long nowMs = Util.getMillis();
        if (steamCheck == null) {
            if (nowMs < nextSteamCheckMs) return;
            nextSteamCheckMs = nowMs + STEAM_CHECK_MS;
            steamCheck = java.util.concurrent.CompletableFuture.supplyAsync(steamRunning::getAsBoolean, Util.backgroundExecutor());
        } else if (steamCheck.isDone()) {
            steamNoticeShown = steamCheck.join();
            steamCheck = null;
            if (steamNoticeShown) SystemToast.addOrUpdate(mc.gui.toastManager(), STEAM_TOAST,
                    Component.translatable("tactile_controller.toast.steam"), Component.translatable("tactile_controller.toast.steam.detail"));
        }
    }

    /** For tests: one tick with a controller connected and Steam running or not. Returns whether the notice has been shown. */
    public static boolean testSteam(boolean running) {
        steamRunning = () -> running;
        nextSteamCheckMs = 0;
        lookForSteam(Minecraft.getInstance());
        return steamNoticeShown;
    }

    private static Component status() {
        ControllerService.Connection c = service.connection();
        if (c == null) return Component.translatable("tactile_controller.toast.not_connected");
        var battery = service.battery();
        return battery == null
                ? connectionText(c.type())
                : Component.translatable("tactile_controller.settings.controller_summary", connectionText(c.type()), battery.percent());
    }

    /** A short notice in the corner, e.g. "Copied". */
    public static void notify(Component title, Component message) {
        toast(title, message);
    }

    private static void toast(Component title, Component message) {
        Minecraft mc = Minecraft.getInstance();
        SystemToast.addOrUpdate(mc.gui.toastManager(), TOAST, title, message);
    }
}

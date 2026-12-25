package io.github.aplite36.tactile.fabric.test;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerService;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.device.OutputReport;
import io.github.aplite36.tactile.core.device.Report;
import io.github.aplite36.tactile.core.haptics.grip.GripStream;
import io.github.aplite36.tactile.core.hid.HidBackend;
import io.github.aplite36.tactile.core.hid.HidConnection;
import io.github.aplite36.tactile.core.hid.HidDeviceInfo;
import io.github.aplite36.tactile.fabric.TactileClient;
import io.github.aplite36.tactile.fabric.TactileInput;
import io.github.aplite36.tactile.fabric.gui.FirstRunScreen;
import io.github.aplite36.tactile.fabric.gui.PermissionScreen;
import io.github.aplite36.tactile.fabric.gui.QuickMenuScreen;
import io.github.aplite36.tactile.fabric.gui.RenameProfileScreen;
import io.github.aplite36.tactile.fabric.gui.SettingsScreen;
import io.github.aplite36.tactile.fabric.gui.TactileControlsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.CommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.JigsawBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.StructureBlockEditScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.FontOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.StructureBlockEntity;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/**
 * A player who presses anything: random buttons, sticks, triggers and pads at random speeds, from a
 * seed, starting in the world and on every screen. Afterwards nothing may be held, broken or stuck.
 * A run that fails is played again with fewer and fewer steps, and the shortest one that still fails
 * is printed with its seed.
 */
public final class StressGameTest implements FabricClientGameTest {
    private static final int GRIPS = Button.L_GRIP.bit | Button.R_GRIP.bit;
    private static final Gson GSON = new Gson();
    //? if >=1.21.9 {
    private static final Object NO_BUTTON = null;
    //?} else
    /*private static final Object NO_BUTTON = -1;*/

    ClientGameTestContext ctx;
    TestSingleplayerContext world;
    int presses, runs, faults;
    final List<String> problems = new ArrayList<>();
    /** Where a run can start, by name. */
    final Map<String, Runnable> starts = new LinkedHashMap<>();

    /** One thing the player does: this state, for a few frames within a tick or a few ticks. */
    record Step(ControllerState state, int ticks) {
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(IDLE);
        titleStarts();
        speedUp(10);
        play("tactile settings", 7, 60);
        starts.clear();
        try (TestSingleplayerContext w = ctx.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            enter(w);
            speedUp(10);
            worldStarts();
            for (String start : List.of("survival", "chest", "chat")) play(start, 7, 60);
            faults("inventory", 7, 30);
            hapticsComeBack(4);
            finish();
        } finally {
            world = null;
            speedUp(1);
            TactileClient.simulate(null);
        }
    }

    void enter(TestSingleplayerContext w) {
        world = w;
        ctx.waitTicks(40);
        //? if >=1.21.11 {
        command("gamerule spawn_mobs false");
        command("gamerule fall_damage false");
        //?} else {
        /*command("gamerule doMobSpawning false");
        command("gamerule fallDamage false");
        *///?}
        command("time set day");
    }

    /** Runs both the server's and the client's ticks this many times faster than real time. */
    void speedUp(int times) {
        if (world != null) command("tick rate " + 20 * times);
        ctx.runOnClient(mc -> {
            try {
                Field f = mc.getDeltaTracker().getClass().getDeclaredField("msPerTick");
                f.setAccessible(true);
                f.setFloat(mc.getDeltaTracker(), 50f / times);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    void finish() {
        check(problems.isEmpty(), "random input leaves nothing broken: " + presses + " presses in " + runs + " runs with " + faults + " faults " + problems);
    }

    void command(String c) {
        world.getServer().runCommand(c);
    }

    // ---- where runs start

    private void screen(String name, Function<Minecraft, Screen> make) {
        starts.put(name, () -> ctx.runOnClient(mc -> mc.gui.setScreen(make.apply(mc))));
    }

    private void mode(String name, String... commands) {
        starts.put(name, () -> {
            for (String c : commands) command(c);
            ctx.waitTicks(3);
        });
    }

    private static <T extends BlockEntity> T here(Minecraft mc, T block) {
        block.setLevel(mc.level);
        return block;
    }

    private void onServer(Consumer<ServerPlayer> what) {
        world.getServer().runOnServer(server -> what.accept(server.getPlayerList().getPlayers().getFirst()));
        ctx.waitTicks(3);
    }

    void menuStarts() {
        //? if >=26.3 || <26.1 {
        screen("options", mc -> new OptionsScreen(mc.gui.screen(), mc.options));
        //?} else
        /*screen("options", mc -> new OptionsScreen(mc.gui.screen(), mc.options, mc.level != null));*/
        screen("video", mc -> new VideoSettingsScreen(mc.gui.screen(), mc, mc.options));
        screen("controls", mc -> new ControlsScreen(mc.gui.screen(), mc.options));
        screen("key binds", mc -> new KeyBindsScreen(mc.gui.screen(), mc.options));
        screen("mouse", mc -> new MouseSettingsScreen(mc.gui.screen(), mc.options));
        screen("sound", mc -> new SoundOptionsScreen(mc.gui.screen(), mc.options));
        screen("chat options", mc -> new ChatOptionsScreen(mc.gui.screen(), mc.options));
        screen("accessibility", mc -> new AccessibilityOptionsScreen(mc.gui.screen(), mc.options));
        screen("skin", mc -> new SkinCustomizationScreen(mc.gui.screen(), mc.options));
        screen("language", mc -> new LanguageSelectScreen(mc.gui.screen(), mc.options, mc.getLanguageManager()));
        screen("font", mc -> new FontOptionsScreen(mc.gui.screen(), mc.options));
        screen("online", mc -> new OnlineOptionsScreen(mc.gui.screen(), mc.options));
        screen("credits", mc -> new CreditsAndAttributionScreen(mc.gui.screen()));
        screen("tactile settings", mc -> new SettingsScreen(mc.gui.screen()));
        for (SettingsScreen.Section s : SettingsScreen.Section.values()) {
            screen("tactile " + s.name().toLowerCase(java.util.Locale.ROOT), mc -> new SettingsScreen(mc.gui.screen(), s));
        }
        screen("tactile controls", mc -> new TactileControlsScreen(mc.gui.screen()));
        screen("tactile first run", mc -> new FirstRunScreen(mc.gui.screen()));
        screen("tactile permission", mc -> new PermissionScreen(mc.gui.screen()));
        screen("tactile quick menu", mc -> new QuickMenuScreen(mc.gui.screen()));
        screen("tactile rename profile", mc -> new RenameProfileScreen(new SettingsScreen(mc.gui.screen())));
    }

    /** From the title screen, before any world is loaded. */
    void titleStarts() {
        menuStarts();
        screen("title", mc -> mc.gui.screen());
        screen("worlds", mc -> new SelectWorldScreen(mc.gui.screen()));
        screen("servers", mc -> new JoinMultiplayerScreen(mc.gui.screen()));
        starts.put("create world", () -> {
            ctx.runOnClient(mc -> CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen())));
            ctx.waitTicks(10);
        });
    }

    void worldStarts() {
        mode("survival", "gamemode survival @a");
        mode("creative", "gamemode creative @a");
        mode("spectator", "gamemode spectator @a");
        mode("boat", "gamemode survival @a", "execute at @p run summon minecraft:oak_boat ~ ~ ~ {Tags:[\"s\"]}",
                "ride @p mount @n[tag=s]");
        mode("minecart", "gamemode survival @a", "execute at @p run summon minecraft:minecart ~ ~ ~ {Tags:[\"s\"]}",
                "ride @p mount @n[tag=s]");
        menuStarts();
        screen("pause", mc -> new PauseScreen(true));
        screen("chat", mc -> new ChatScreen("", false));
        screen("command", mc -> new ChatScreen("/", false));
        screen("inventory", mc -> new InventoryScreen(mc.player));
        starts.put("creative inventory", () -> {
            command("gamemode creative @a");
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> mc.gui.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true)));
        });
        screen("stats", mc -> new StatsScreen(mc.gui.screen(), mc.player.getStats()));
        screen("advancements", mc -> new AdvancementsScreen(mc.player.connection.getAdvancements()));
        screen("social", mc -> new SocialInteractionsScreen());
        //? if >=1.21.9
        screen("debug options", mc -> new net.minecraft.client.gui.screens.debug.DebugOptionsScreen());
        screen("confirm", mc -> new ConfirmScreen(yes -> mc.gui.setScreen(null), Component.literal("Sure?"), Component.literal("Yes or no")));
        screen("book", mc -> new BookViewScreen(new BookViewScreen.BookAccess(
                List.of(Component.literal("one"), Component.literal("two"), Component.literal("three")))));
        screen("write book", mc -> new BookEditScreen(mc.player, new ItemStack(Items.WRITABLE_BOOK), InteractionHand.MAIN_HAND, WritableBookContent.EMPTY));
        screen("command block", mc -> new CommandBlockEditScreen(here(mc, new CommandBlockEntity(mc.player.blockPosition(), Blocks.COMMAND_BLOCK.defaultBlockState()))));
        screen("structure block", mc -> new StructureBlockEditScreen(here(mc, new StructureBlockEntity(mc.player.blockPosition(), Blocks.STRUCTURE_BLOCK.defaultBlockState()))));
        screen("jigsaw", mc -> new JigsawBlockEditScreen(here(mc, new JigsawBlockEntity(mc.player.blockPosition(), Blocks.JIGSAW.defaultBlockState()))));
        starts.put("sign", () -> {
            command("execute at @p run setblock ~2 ~ ~ minecraft:oak_sign");
            ctx.waitTicks(3);
            onServer(p -> p.openTextEdit((SignBlockEntity) p.level().getBlockEntity(p.blockPosition().east(2)), net.minecraft.world.level.block.entity.SignTextSlot.values()[0]));
        });
        for (String block : List.of("chest", "barrel", "furnace", "blast_furnace", "smoker", "crafting_table", "anvil",
                "grindstone", "enchanting_table", "stonecutter", "loom", "cartography_table", "smithing_table",
                "brewing_stand", "dispenser", "hopper", "shulker_box", "crafter", "beacon")) {
            starts.put(block, () -> {
                command("execute at @p run setblock ~2 ~ ~ minecraft:" + block);
                ctx.waitTicks(3);
                onServer(p -> {
                    BlockPos at = p.blockPosition().east(2);
                    p.openMenu(p.level().getBlockState(at).getMenuProvider(p.level(), at));
                });
            });
        }
        starts.put("horse", () -> {
            command("execute at @p run summon minecraft:horse ~2 ~ ~ {Tame:1b,NoAI:1b,Tags:[\"s\"]}");
            ctx.waitTicks(3);
            onServer(p -> {
                AbstractHorse h = p.level().getEntitiesOfClass(AbstractHorse.class, p.getBoundingBox().inflate(5)).getFirst();
                h.openCustomInventoryScreen(p);
            });
        });
        //? if >=1.21.6 {
        mode("dialog", "dialog show @a {type:\"minecraft:confirmation\",title:\"Hi\",inputs:[{type:\"minecraft:text\",key:\"a\",label:\"Name\"},"
                + "{type:\"minecraft:boolean\",key:\"b\",label:\"On\"},{type:\"minecraft:number_range\",key:\"c\",label:\"N\",start:0,end:10}],"
                + "yes:{label:\"Yes\"},no:{label:\"No\"}}");
        //?}
        mode("death", "gamemode survival @a", "kill @a");
        mode("bed", "gamemode survival @a", "time set midnight", "execute at @p run setblock ~1 ~ ~ minecraft:red_bed[part=foot,facing=east]",
                "execute at @p run setblock ~2 ~ ~ minecraft:red_bed[part=head,facing=east]");
    }

    // ---- the random player

    /** The steps for a seed. They don't depend on what the game does, so the same seed always does the same. */
    static List<Step> steps(long seed, int count) {
        Random r = new Random(seed);
        Button[] all = Button.all();
        List<Button> buttons = new ArrayList<>();
        // Each seed has its favourites, so some mash one button and some use everything.
        for (Button b : all) if (!b.isSensor()) for (int i = r.nextInt(5); i > 0; i--) buttons.add(b);
        if (buttons.isEmpty()) buttons.add(Button.A);
        boolean fast = r.nextInt(3) == 0;
        double sticks = r.nextDouble() * 0.5, pads = r.nextDouble() * 0.6, triggers = r.nextDouble() * 0.3;
        int held = GRIPS, lx = 0, ly = 0, rx = 0, ry = 0, lt = 0, rt = 0;
        int[] left = new int[2], right = new int[2];
        List<Step> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (r.nextInt(3) != 0) {
                Button b = buttons.get(r.nextInt(buttons.size()));
                held ^= b.bit;
                if (r.nextInt(12) == 0) held ^= buttons.get(r.nextInt(buttons.size())).bit;
            } else if (r.nextBoolean()) {
                held &= GRIPS | Button.L_PAD_TOUCH.bit | Button.R_PAD_TOUCH.bit;
            }
            if (r.nextDouble() < sticks) {
                boolean l = r.nextBoolean(), centre = r.nextInt(3) == 0;
                int x = centre ? r.nextInt(3000) - 1500 : axis(r), y = centre ? r.nextInt(3000) - 1500 : axis(r);
                if (l) {
                    lx = x;
                    ly = y;
                } else {
                    rx = x;
                    ry = y;
                }
                held = r.nextBoolean() ? held ^ (l ? Button.L_STICK_TOUCH.bit : Button.R_STICK_TOUCH.bit) : held;
            }
            if (r.nextDouble() < triggers) {
                int v = r.nextInt(3) == 0 ? 0 : r.nextInt(FULL + 1);
                if (r.nextBoolean()) lt = v;
                else rt = v;
            }
            if (r.nextDouble() < pads) {
                boolean l = r.nextInt(3) == 0;
                int bit = l ? Button.L_PAD_TOUCH.bit : Button.R_PAD_TOUCH.bit;
                int[] at = l ? left : right;
                if ((held & bit) == 0 || r.nextInt(6) == 0) {
                    held ^= bit;
                    at[0] = axis(r);
                    at[1] = axis(r);
                }
            }
            for (int[] at : new int[][]{left, right}) {
                at[0] = Math.clamp(at[0] + (int) (r.nextGaussian() * 6000), -32768, 32767);
                at[1] = Math.clamp(at[1] + (int) (r.nextGaussian() * 6000), -32768, 32767);
            }
            if (r.nextInt(200) == 0) held ^= GRIPS;
            int ticks = fast ? r.nextInt(2) : r.nextInt(8) == 0 ? 3 + r.nextInt(12) : r.nextInt(4);
            boolean lTouch = (held & Button.L_PAD_TOUCH.bit) != 0, rTouch = (held & Button.R_PAD_TOUCH.bit) != 0;
            out.add(new Step(new ControllerState(++seq, held, lt, rt, lx, ly, rx, ry,
                    lTouch ? left[0] : 0, lTouch ? left[1] : 0, lTouch ? r.nextInt(FULL) : 0,
                    rTouch ? right[0] : 0, rTouch ? right[1] : 0, rTouch ? r.nextInt(FULL) : 0,
                    0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1), ticks));
        }
        return out;
    }

    private static int axis(Random r) {
        return r.nextInt(4) == 0 ? (r.nextBoolean() ? FULL : -FULL) : r.nextInt(2 * FULL + 1) - FULL;
    }

    private static long mix(String start, long seed) {
        return seed * 1000003 + start.hashCode();
    }

    private static int countPresses(List<Step> steps) {
        int n = 0, was = 0;
        for (Step s : steps) {
            int now = s.state().buttons() & Button.KNOWN_BITS & ~GRIPS;
            if (s.state().leftTriggerValue() >= 0.35f) now |= 1 << 30;
            if (s.state().rightTriggerValue() >= 0.35f) now |= 1 << 31;
            n += Integer.bitCount(now & ~was);
            was = now;
        }
        return n;
    }

    /** One run. A failure is shrunk, printed and kept for {@link #finish}. */
    void play(String start, long seed, int count) {
        List<Step> steps = steps(mix(start, seed), count);
        runs++;
        presses += countPresses(steps);
        System.out.println("[stress] " + start + " seed " + seed + " at " + presses + " presses");
        String problem = attempt(start, steps);
        if (problem == null) return;
        System.out.println("[stress] FAILED " + start + " seed " + seed + " steps " + count + ": " + problem);
        String kind = kind(problem);
        int tries = 0;
        boolean again = false;
        for (int chunk = steps.size() / 2; chunk >= 1 && tries < 40; chunk /= 2) {
            for (int at = 0; at < steps.size() && tries < 40; ) {
                List<Step> fewer = new ArrayList<>(steps.subList(0, at));
                fewer.addAll(steps.subList(Math.min(steps.size(), at + chunk), steps.size()));
                tries++;
                String p = attempt(start, fewer);
                if (p != null && kind(p).equals(kind)) {
                    steps = fewer;
                    problem = p;
                    again = true;
                } else {
                    at += chunk;
                }
            }
        }
        StringBuilder b = new StringBuilder(start + " seed " + seed + ": " + problem + (again ? "" : " (not seen again)"));
        if (steps.size() <= 12) for (Step s : steps) b.append("\n    ").append(describe(s));
        System.out.println("[stress] SHRUNK to " + steps.size() + " steps: " + b);
        problems.add(b.toString());
    }

    private static String kind(String problem) {
        int colon = problem.indexOf(':');
        return colon < 0 ? problem : problem.substring(0, colon);
    }

    static String describe(Step step) {
        ControllerState s = step.state();
        StringBuilder b = new StringBuilder();
        for (Button k : Button.all()) if (s.pressed(k) && k != Button.L_GRIP && k != Button.R_GRIP) b.append(k).append(' ');
        return b + "L " + s.leftX() + "," + s.leftY() + " R " + s.rightX() + "," + s.rightY() + " LT " + s.leftTrigger()
                + " RT " + s.rightTrigger() + " lpad " + s.leftPadX() + "," + s.leftPadY() + " rpad " + s.rightPadX() + ","
                + s.rightPadY() + " ticks " + step.ticks();
    }

    private String attempt(String start, List<Step> steps) {
        fresh();
        starts.get(start).run();
        try {
            for (Step s : steps) {
                TactileClient.simulate(s.state());
                ctx.runOnClient(mc -> {
                    guard(mc);
                    if (s.ticks() == 0) TactileClient.frame(0.008, mc.mouseHandler.isMouseGrabbed());
                });
                if (s.ticks() > 0) ctx.waitTicks(s.ticks());
            }
            return broken();
        } catch (RuntimeException | Error e) {
            StringBuilder b = new StringBuilder("exception: ");
            for (Throwable t = e; t != null; t = t.getCause()) {
                b.append(t).append(" at ").append(t.getStackTrace().length == 0 ? "?" : t.getStackTrace()[0]).append("; ");
            }
            return b.toString();
        }
    }

    /** Back to a known game: default settings, one profile, a healthy player on flat ground. */
    private void fresh() {
        TactileClient.simulate(rest());
        ctx.runOnClient(mc -> {
            if (mc.level != null && mc.player != null) {
                if (mc.player.isDeadOrDying()) mc.player.respawn();
                mc.player.closeContainer();
            }
            mc.gui.setScreen(mc.level == null ? new TitleScreen() : null);
        });
        ctx.waitTicks(3);
        ctx.runOnClient(StressGameTest::release);
        ctx.waitFor(mc -> mc.gui.overlay() == null, 1200);
        ctx.restoreDefaultGameOptions();
        ctx.runOnClient(mc -> {
            try (var files = Files.list(profiles())) {
                for (Path p : files.toList()) Files.delete(p);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            TactileConfig c = new TactileConfig();
            c.firstRunDone = true;
            TactileClient.useProfile(c);
        });
        if (world == null) return;
        command("gamemode survival @a");
        command("kill @e[type=!player]");
        command("clear @a");
        command("give @a minecraft:cobblestone 33");
        command("give @a minecraft:diamond_pickaxe");
        command("give @a minecraft:bread 5");
        command("effect give @a minecraft:instant_health 1 10 true");
        command("time set day");
        command("fill -4 149 -4 4 149 4 minecraft:stone");
        command("fill -4 150 -4 4 153 4 minecraft:air");
        command("tp @a 0 150 0 0 0");
        ctx.waitTicks(3);
    }

    private static Path profiles() {
        return TactileClient.loader().configDir().resolve("tactile_controller").resolve("profiles");
    }

    static ControllerState rest() {
        return press(Button.L_GRIP, Button.R_GRIP);
    }

    /** Buttons that leave the world, delete something or open a browser. */
    private static final Set<String> OFF_LIMITS = Set.of("menu.returnToMenu", "menu.disconnect", "menu.quit", "menu.online",
            "menu.sendFeedback", "menu.reportBugs", "deathScreen.titleScreen", "selectWorld.create", "selectWorld.select",
            "selectWorld.delete", "selectWorld.deleteButton", "selectWorld.edit", "selectWorld.recreate", "chat.link.open",
            "options.fullscreen", "options.exclusiveFullscreen");

    private static void guard(Minecraft mc) {
        if (mc.gui.screen() != null) guard(mc.gui.screen());
    }

    private static void guard(ContainerEventHandler in) {
        for (var child : in.children()) {
            if (child instanceof AbstractWidget w) {
                String text = w.getMessage().getString();
                for (String key : OFF_LIMITS) if (text.startsWith(Component.translatable(key).getString())) w.active = false;
            }
            if (child instanceof ContainerEventHandler inner) guard(inner);
        }
    }

    // ---- what must be true once the controller is at rest

    private static String pointerOff(Minecraft mc) {
        if (mc.gui.screen() == null) return null;
        double x = mc.mouseHandler.getScaledXPos(mc.getWindow()), y = mc.mouseHandler.getScaledYPos(mc.getWindow());
        boolean parked = x < -900 && y < -900;
        return parked || x >= 0 && y >= 0 && x < mc.getWindow().getGuiScaledWidth() && y < mc.getWindow().getGuiScaledHeight()
                ? null : "pointer off screen: " + x + "," + y + " on " + name(mc.gui.screen());
    }

    /**
     * A controller that drops out hands the pointer back to the real mouse, which can be outside the
     * window. The right pad has to bring it back, once the on-screen keyboard is out of the way.
     */
    private String pointerComesBack() {
        if (ctx.computeOnClient(StressGameTest::pointerOff) == null) return null;
        if (ctx.computeOnClient(mc -> TactileClient.keyboardShown())) tap(ctx, press(Button.L_GRIP, Button.R_GRIP, Button.B));
        for (int x = 0; x <= 9000; x += 3000) {
            TactileClient.simulate(pad(x, 0));
            ctx.waitTicks(2);
        }
        TactileClient.simulate(rest());
        ctx.waitTicks(2);
        String off = ctx.computeOnClient(mc -> !TactileClient.controllerHasPointer() ? "the pad doesn't take the pointer" : pointerOff(mc));
        System.out.println("[stress] pointer was with the mouse, outside the window; after the pad: " + (off == null ? "back" : off));
        return off;
    }

    private String broken() {
        TactileClient.simulate(rest());
        ctx.waitTicks(4);
        String held = ctx.computeOnClient(StressGameTest::held);
        if (held != null) return held;
        String pointer = ctx.computeOnClient(StressGameTest::pointerOff);
        if (pointer != null) return pointer;
        String stuck = leave();
        if (stuck != null) return stuck;
        ctx.waitTicks(3);
        held = ctx.computeOnClient(StressGameTest::held);
        if (held != null) return held + " after leaving";
        return ctx.computeOnClient(mc -> settings());
    }

    // ---- a controller that comes and goes

    /** How a controller can go away. */
    enum Fault { UNPLUGGED, PUCK_LOST_IT, SILENT, THROWS, UNPLUGGED_FOR_A_MOMENT }

    /** A pretend controller on a pretend puck, sending 250 reports a second to the real reader. */
    static final class Pad implements HidBackend {
        volatile ControllerState state = rest();
        volatile Fault fault;
        volatile boolean plugged = true;
        volatile int writeMs;
        final List<OutputReport> written = new ArrayList<>();
        private int seq;

        /** Puts it in place of the real USB devices. */
        static Pad plugIn() {
            Pad pad = new Pad();
            try {
                Field f = ControllerService.class.getDeclaredField("backend");
                f.setAccessible(true);
                f.set(TactileClient.service(), pad);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            TactileClient.simulate(null);
            return pad;
        }

        void replug() {
            fault = null;
            plugged = true;
        }

        @Override
        public List<HidDeviceInfo> enumerate(int vendorId) {
            return plugged ? List.of(new HidDeviceInfo("pad", ControllerService.VALVE, ControllerService.PID_PUCK_PROTEUS,
                    2, 0xFF00, 1, "Pretend controller")) : List.of();
        }

        @Override
        public HidConnection open(String path) {
            return new HidConnection() {
                private volatile boolean closed;

                @Override
                public int read(byte[] buf, int timeoutMs) {
                    sleep(4);
                    Fault f = fault;
                    if (closed || f == Fault.UNPLUGGED || f == Fault.UNPLUGGED_FOR_A_MOMENT) {
                        if (f == Fault.UNPLUGGED_FOR_A_MOMENT) replug();
                        else plugged = f == null;
                        return -1;
                    }
                    if (f == Fault.THROWS) throw new Error("Invalid memory access");
                    if (f == Fault.SILENT) return 0;
                    ByteBuffer b = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
                    if (f == Fault.PUCK_LOST_IT) {
                        b.put((byte) Report.ID_WIRELESS).put((byte) 1);
                        return 2;
                    }
                    ControllerState s = state;
                    b.put((byte) Report.ID_STATE).put((byte) ++seq).putInt(s.buttons());
                    for (int v : new int[]{s.leftTrigger(), s.rightTrigger(), s.leftX(), s.leftY(), s.rightX(), s.rightY(),
                            s.leftPadX(), s.leftPadY(), s.leftPadPressure(), s.rightPadX(), s.rightPadY(), s.rightPadPressure()}) {
                        b.putShort((short) v);
                    }
                    while (b.position() < 46) b.put((byte) 0);
                    return 46;
                }

                @Override
                public boolean send(OutputReport r) {
                    if (closed || fault != null) return false;
                    if (writeMs > 0) sleep(writeMs);
                    synchronized (written) {
                        written.add(r);
                    }
                    return true;
                }

                @Override
                public void close() {
                    closed = true;
                }
            };
        }

        private static void sleep(int ms) {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void connected(boolean yes) {
        ctx.waitFor(mc -> (TactileClient.service().status() == ControllerService.Status.CONNECTED) == yes
                && (TactileClient.haptics().format() != null) == yes, 1200);
        ctx.waitTicks(2);
    }

    /** Random input from a controller that goes away in the middle of it, every way it can. */
    void faults(String start, long seed, int count) {
        System.out.println("[stress] faults " + start + " seed " + seed);
        fresh();
        starts.get(start).run();
        Pad pad = Pad.plugIn();
        Random r = new Random(mix(start, seed));
        String problem = null;
        List<Step> steps = steps(mix(start, seed), count);
        presses += countPresses(steps);
        runs++;
        try {
            connected(true);
            for (int i = 0; i < steps.size() && problem == null; i++) {
                pad.state = steps.get(i).state();
                ctx.runOnClient(StressGameTest::guard);
                ctx.waitTicks(1 + steps.get(i).ticks());
                if (i % 10 != 9) continue;
                Fault f = Fault.values()[r.nextInt(Fault.values().length)];
                faults++;
                System.out.println("[stress] fault " + f);
                pad.fault = f;
                if (f == Fault.UNPLUGGED_FOR_A_MOMENT) {
                    ctx.waitFor(mc -> pad.fault == null, 1200);
                    ctx.waitTicks(2);
                } else {
                    connected(false);
                    problem = ctx.computeOnClient(StressGameTest::held);
                    if (problem != null) problem += " after " + f + " at step " + i;
                    pad.replug();
                }
                connected(true);
            }
            pad.state = rest();
            ctx.waitTicks(4);
        } catch (RuntimeException | Error e) {
            problem = "exception: " + e;
        } finally {
            TactileClient.simulate(rest());
            pad.fault = Fault.UNPLUGGED;
        }
        if (problem == null) problem = pointerComesBack();
        if (problem == null) problem = broken();
        if (problem == null) return;
        System.out.println("[stress] FAILED faults " + start + " seed " + seed + ": " + problem);
        problems.add("faults " + start + " seed " + seed + ": " + problem);
    }

    /** The grips still work after the controller drops out for a moment: the old stream's stop comes before the new one's start. */
    void hapticsComeBack(int times) {
        Pad pad = Pad.plugIn();
        try {
            for (int i = 0; i < times; i++) {
                pad.writeMs = i % 4;
                connected(true);
                synchronized (pad.written) {
                    pad.written.clear();
                }
                pad.fault = Fault.UNPLUGGED_FOR_A_MOMENT;
                ctx.waitFor(mc -> pad.fault == null, 1200);
                ctx.waitTicks(2);
                connected(true);
                ctx.waitTicks(20);
                byte[] last = null;
                synchronized (pad.written) {
                    for (OutputReport w : pad.written) if (w.id() == GripStream.SETUP_REPORT) last = w.body();
                }
                if (last == null || last[0] != 2) problems.add("grips left off after reconnect " + i);
            }
        } finally {
            TactileClient.simulate(rest());
            pad.fault = Fault.UNPLUGGED;
        }
    }

    private static String name(Screen s) {
        return s == null ? "the game" : s.getClass().getSimpleName();
    }

    static String held(Minecraft mc) {
        for (KeyMapping k : mc.options.keyMappings) {
            boolean toggles = k instanceof ToggleKeyMapping && (k == mc.options.keyShift && mc.options.toggleCrouch().get()
                    || k == mc.options.keySprint && mc.options.toggleSprint().get()
                    //? if >=1.21.9 {
                    || k == mc.options.keyAttack && mc.options.toggleAttack().get()
                    || k == mc.options.keyUse && mc.options.toggleUse().get()
                    //?}
                    );
            if (k.isDown() && !toggles) return "key held: " + k.getName() + " on " + name(mc.gui.screen());
        }
        boolean sneakStays = TactileClient.config().movement.sneakMode == TactileConfig.SneakMode.TOGGLE;
        if (TactileInput.moving() || TactileInput.jump || TactileInput.sprint || TactileInput.sneak && !sneakStays) {
            return "input held: move " + TactileInput.right + "," + TactileInput.forward + " jump " + TactileInput.jump
                    + " sprint " + TactileInput.sprint + " sneak " + TactileInput.sneak + " on " + name(mc.gui.screen());
        }
        try {
            Object button = activeButton().get(mc.mouseHandler);
            return Objects.equals(button, NO_BUTTON) ? null : "mouse button held: " + button + " on " + name(mc.gui.screen());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field activeButton() throws ReflectiveOperationException {
        Field f = MouseHandler.class.getDeclaredField("activeButton");
        f.setAccessible(true);
        return f;
    }

    /** So what one run leaves held doesn't fail the next. */
    private static void release(Minecraft mc) {
        KeyMapping.releaseAll();
        try {
            activeButton().set(mc.mouseHandler, NO_BUTTON);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** B, and then Menu, must get out of anything but death, where A presses Respawn once the D-pad has selected it. */
    private String leave() {
        List<String> seen = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            Screen on = ctx.computeOnClient(mc -> mc.gui.screen());
            if (on == null || on instanceof TitleScreen) return null;
            seen.add(name(on));
            boolean dead = on instanceof DeathScreen;
            if (dead) ctx.waitTicks(22);
            ctx.runOnClient(StressGameTest::guard);
            if (dead) tap(ctx, press(Button.L_GRIP, Button.R_GRIP, Button.DPAD_UP));
            TactileClient.simulate(press(Button.L_GRIP, Button.R_GRIP, dead ? Button.A : i < 11 ? Button.B : Button.MENU));
            ctx.waitTicks(2);
            TactileClient.simulate(rest());
            ctx.waitTicks(3);
        }
        return "can't leave: " + seen;
    }

    /** What's saved is what's in use, and it reads back as the same valid settings. */
    private static String settings() {
        TactileConfig live = TactileClient.config();
        try {
            String now = GSON.toJson(live);
            Path file = TactileClient.loader().configDir().resolve("tactile_controller.json");
            TactileConfig saved = GSON.fromJson(Files.readString(file), TactileConfig.class);
            if (!JsonParser.parseString(now).equals(JsonParser.parseString(GSON.toJson(saved)))) {
                return "settings not saved: in use " + now + " saved " + GSON.toJson(saved);
            }
            if (!GSON.toJson(saved.repair()).equals(now)) return "settings out of range: " + now;
            try (var files = Files.list(profiles())) {
                for (Path p : files.toList()) GSON.fromJson(Files.readString(p), TactileConfig.class).repair();
            }
        } catch (IOException | RuntimeException e) {
            return "settings unreadable: " + e;
        }
        return null;
    }
}

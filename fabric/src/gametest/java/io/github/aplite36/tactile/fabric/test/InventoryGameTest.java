package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.Comparator;
import java.util.function.Consumer;
import java.util.function.Function;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** Spreading a stack with R2 every way a person might, and the block screens that have more than slots. */
public final class InventoryGameTest implements FabricClientGameTest {
    private static final int FULL = 32767;
    /** The first hotbar slot in the survival inventory, where the stack starts, and one to spread from. */
    private static final int HOTBAR = 36, BAG = 9;

    private ClientGameTestContext ctx;
    private TestSingleplayerContext world;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(IDLE);
        try (TestSingleplayerContext w = ctx.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            world = w;
            ctx.waitTicks(40);
            command("gamemode survival @a");
            command("time set day");
            spreading();
            screens();
        } finally {
            TactileClient.simulate(null);
        }
    }

    private void command(String c) {
        world.getServer().runCommand(c);
    }

    private void hold(ControllerState s, int ticks) {
        TactileClient.simulate(s);
        ctx.waitTicks(ticks);
    }

    private void point(double[] at) {
        ctx.runOnClient(mc -> TactileClient.testMoveCursor(at[0], at[1]));
        ctx.waitTicks(1);
    }

    private static ControllerState r2(int buttons, int stickX) {
        return state(buttons, stickX, 0, 0, 0, 0, FULL);
    }

    private void openInventory() {
        command("clear @a");
        command("give @a minecraft:cobblestone 15");
        ctx.waitTicks(5);
        hold(press(Button.Y), 4);
        hold(IDLE, 10); // so clicks from the last time are long gone
        point(slotCentre(ctx, HOTBAR));
    }

    /** What's in five slots in a row, then what's in hand; closes the inventory. */
    private String counts(int first) {
        hold(IDLE, 5);
        String out = ctx.computeOnClient(mc -> {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 5; i++) b.append(mc.player.inventoryMenu.getSlot(first + i).getItem().getCount()).append(' ');
            return b + "hand " + mc.player.inventoryMenu.getCarried().getCount();
        });
        hold(press(Button.B), 3);
        hold(IDLE, 3);
        return out;
    }

    private void dpadRight(int times) {
        for (int i = 0; i < times; i++) {
            hold(r2(Button.DPAD_RIGHT.bit, 0), 1);
            hold(r2(0, 0), 1);
        }
    }

    private void expect(String what, String expected, String got) {
        check(expected.equals(got), what + " (" + got + ")");
    }

    private void spreading() {
        openInventory();
        hold(press(Button.A), 1);
        hold(IDLE, 1);
        hold(r2(0, 0), 1);
        dpadRight(2);
        expect("A then R2 straight after spreads, with no double-click", "5 5 5 0 0 hand 0", counts(HOTBAR));

        openInventory();
        hold(r2(0, 0), 1);
        dpadRight(4);
        expect("holding R2 on a stack picks it up and spreads it", "3 3 3 3 3 hand 0", counts(HOTBAR));

        openInventory();
        hold(r2(0, 0), 2);
        expect("tapping R2 only picks it up", "0 0 0 0 0 hand 15", counts(HOTBAR));

        openInventory();
        hold(press(Button.A), 1);
        hold(IDLE, 1);
        point(slotCentre(ctx, BAG));
        hold(r2(0, 0), 1);
        dpadRight(2);
        expect("the slot a spread starts on counts", "5 5 5 0 0 hand 0", counts(BAG));

        openInventory();
        hold(press(Button.A), 1);
        hold(IDLE, 1);
        point(slotCentre(ctx, BAG));
        double end = slotCentre(ctx, BAG + 4)[0] - 4;
        hold(r2(0, 0), 1);
        for (int i = 0; i < 60 && ctx.computeOnClient(mc -> mc.mouseHandler.getScaledXPos(mc.getWindow())) < end; i++) hold(r2(0, FULL), 1);
        expect("the stick spreads over every slot it passes", "3 3 3 3 3 hand 0", counts(BAG));

        openInventory();
        hold(press(Button.A), 1);
        hold(IDLE, 1);
        point(slotCentre(ctx, BAG));
        // A hard flick: right across the pad in a couple of reports.
        int touch = Button.R_PAD_TOUCH.bit;
        for (int i = 0; i < 3; i++) hold(flick(touch, -30000), 1);
        ctx.waitTicks(1);
        for (int x : new int[]{-10000, 10000, 30000}) hold(flick(touch, x), 1);
        hold(IDLE, 5);
        String flicked = ctx.computeOnClient(mc -> {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 9; i++) b.append(mc.player.inventoryMenu.getSlot(BAG + i).getItem().getCount());
            return b.toString();
        });
        // Every slot up to the last one reached has some: no gaps.
        check(flicked.matches("[1-9]{3,9}0*"), "a flick on the trackpad skips no slots (" + flicked + ")");
        hold(press(Button.B), 3);
        hold(IDLE, 3);

        // A stack in hand, pointing outside the window.
        openInventory();
        hold(press(Button.A), 1);
        hold(IDLE, 1);
        point(new double[]{20, 40});
        ctx.takeScreenshot("tactile-inventory-drop-hint");
        hold(press(Button.A), 1);
        expect("A outside the window drops the stack, as the hint says", "0 0 0 0 0 hand 0", counts(HOTBAR));
    }

    private static ControllerState flick(int buttons, int x) {
        return new ControllerState(++seq, buttons, 0, FULL, 0, 0, 0, 0, 0, 0, 0, x, 0, 1000, 0,
                0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, -1);
    }

    // ---- the other screens

    private void onServer(Consumer<ServerPlayer> what) {
        world.getServer().runOnServer(server -> what.accept(server.getPlayerList().getPlayers().getFirst()));
        ctx.waitTicks(4);
    }

    private <T> T fromServer(Function<ServerPlayer, T> what) {
        return world.getServer().computeOnServer(server -> what.apply(server.getPlayerList().getPlayers().getFirst()));
    }

    /** Puts a block two along from the player and opens it. */
    private void openBlock(String block) {
        command("clear @a");
        command("execute at @p run setblock ~2 ~ ~ minecraft:" + block);
        ctx.waitTicks(3);
        onServer(p -> {
            BlockPos at = p.blockPosition().east(2);
            p.openMenu(p.level().getBlockState(at).getMenuProvider(p.level(), at));
        });
        ctx.waitTicks(4);
    }

    private void put(int slot, ItemStack stack) {
        onServer(p -> p.containerMenu.getSlot(slot).set(stack));
    }

    private boolean has(int slot) {
        ctx.waitTicks(4);
        return fromServer(p -> p.containerMenu.getSlot(slot).hasItem());
    }

    private double[] cursor() {
        return ctx.computeOnClient(mc -> new double[]{mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow())});
    }

    /** Steps towards a point with the D-pad alone. */
    private boolean walk(double[] to) {
        boolean sideways = false;
        for (int i = 0; i < 40; i++) {
            double[] at = cursor();
            double dx = to[0] - at[0], dy = to[1] - at[1];
            if (Math.abs(dx) < 2 && Math.abs(dy) < 2) return true;
            boolean x = Math.abs(dy) < 2 || (Math.abs(dx) >= 2 && (sideways || Math.abs(dx) > Math.abs(dy)));
            tap(ctx, press(x ? (dx > 0 ? Button.DPAD_RIGHT : Button.DPAD_LEFT) : (dy > 0 ? Button.DPAD_DOWN : Button.DPAD_UP)));
            double[] now = cursor();
            sideways = !x && now[0] == at[0] && now[1] == at[1];
        }
        return false;
    }

    private void close() {
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(3);
    }

    /** From the bottom right of the player's own slots, up to the first thing to press, then A. */
    private void pressFirstWidget(String screen) {
        point(lastSlot());
        var widgets = ctx.computeOnClient(mc -> TactileClient.testWidgets());
        check(!widgets.isEmpty(), screen + " has something to press");
        double[] top = widgets.stream().min(Comparator.<double[]>comparingDouble(w -> w[1]).thenComparingDouble(w -> w[0])).get();
        check(walk(top), "the D-pad reaches it in " + screen);
        ctx.takeScreenshot("tactile-screen-" + screen);
        tap(ctx, press(Button.A));
    }

    private double[] lastSlot() {
        int last = ctx.computeOnClient(mc -> mc.player.containerMenu.slots.size()) - 1;
        return slotCentre(ctx, last);
    }

    /** Carries a stack from the hotbar into one of the block's own slots with the D-pad and A. */
    private void carryInto(String screen, String item, int slot) {
        command("give @a minecraft:" + item);
        ctx.waitTicks(4);
        int from = ctx.computeOnClient(mc -> {
            var slots = mc.player.containerMenu.slots;
            for (int i = 0; i < slots.size(); i++) if (slots.get(i).hasItem()) return i;
            return -1;
        });
        point(slotCentre(ctx, from));
        tap(ctx, press(Button.A));
        check(walk(slotCentre(ctx, slot)), "the D-pad reaches the slots in " + screen);
        tap(ctx, press(Button.A));
        check(has(slot), "and A places an item in " + screen);
    }

    /** How many the picked trade gives: each one in the test gives a different number. */
    private int result() {
        return fromServer(p -> p.containerMenu.getSlot(2).getItem().getCount());
    }

    private void screens() {
        command("gamemode creative @a");
        openBlock("enchanting_table");
        put(0, new ItemStack(Items.DIAMOND_SWORD));
        put(1, new ItemStack(Items.LAPIS_LAZULI, 3));
        pressFirstWidget("enchanting");
        ctx.waitTicks(4);
        check(fromServer(p -> p.containerMenu.getSlot(0).getItem().isEnchanted()), "A enchants the sword");
        close();

        openBlock("stonecutter");
        put(0, new ItemStack(Items.STONE, 4));
        pressFirstWidget("stonecutter");
        check(has(1), "A picks a stonecutter recipe");
        close();

        openBlock("loom");
        put(0, new ItemStack(Items.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE)));
        put(1, new ItemStack(Items.DYE.pick(net.minecraft.world.item.DyeColor.BLACK)));
        pressFirstWidget("loom");
        check(has(3), "A picks a loom pattern");
        for (int i = 0; i < 5; i++) tap(ctx, press(Button.DPAD_DOWN));
        ctx.takeScreenshot("tactile-screen-loom-down");
        close();

        openBlock("cartography_table");
        carryInto("cartography", "paper", 1);
        close();
        openBlock("smithing_table");
        carryInto("smithing", "netherite_upgrade_smithing_template", 0);
        close();

        command("execute at @p run fill ~2 ~-1 ~-1 ~4 ~-1 ~1 minecraft:iron_block");
        command("execute at @p run setblock ~2 ~ ~ minecraft:air");
        command("execute at @p run setblock ~3 ~ ~ minecraft:beacon");
        ctx.waitTicks(170); // a beacon looks for its pyramid every four seconds
        onServer(p -> {
            BlockPos at = p.blockPosition().east(3);
            p.openMenu(p.level().getBlockState(at).getMenuProvider(p.level(), at));
        });
        ctx.waitTicks(4);
        put(0, new ItemStack(Items.IRON_INGOT));
        int before = ctx.computeOnClient(mc -> TactileClient.testWidgets().size());
        pressFirstWidget("beacon");
        int after = ctx.computeOnClient(mc -> TactileClient.testWidgets().size());
        check(after > before, "A picks a beacon power (" + before + " buttons, then " + after + ")");
        close();

        command("execute at @p run summon minecraft:villager ~1 ~ ~1 {NoAI:1b}");
        ctx.waitTicks(4);
        command("clear @a");
        command("give @a minecraft:emerald 5");
        onServer(p -> {
            AbstractVillager v = p.level().getEntitiesOfClass(AbstractVillager.class, p.getBoundingBox().inflate(4)).getFirst();
            for (int i = 1; i <= 10; i++) { // more than fit, so the list scrolls
                v.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD), new ItemStack(Items.BREAD, i), 10, 1, 0.05f));
            }
            v.setTradingPlayer(p);
            v.openTradingScreen(p, Component.literal("Trades"), 1);
        });
        ctx.waitTicks(4);
        pressFirstWidget("trades");
        check(has(0), "A picks a trade and puts the emeralds in");
        // The list is longer than its window: the D-pad scrolls it, down to the end and back up.
        for (int i = 0; i < 9; i++) tap(ctx, press(Button.DPAD_DOWN));
        ctx.takeScreenshot("tactile-screen-trades-end");
        tap(ctx, press(Button.A));
        ctx.waitTicks(4);
        check(result() == 10, "the D-pad scrolls down to the last trade (" + result() + ")");
        for (int i = 0; i < 9; i++) tap(ctx, press(Button.DPAD_UP));
        tap(ctx, press(Button.A));
        ctx.waitTicks(4);
        check(result() == 1, "and back up to the first (" + result() + ")");
        close();
    }
}

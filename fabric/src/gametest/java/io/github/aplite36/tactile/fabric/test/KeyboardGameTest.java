package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.screen.OnScreenKeyboard;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CommandBlockEditScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CommandBlockEntity;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.stream.IntStream;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.*;

/** How the on-screen keyboard's keys look, read from pictures of them. */
public final class KeyboardGameTest implements FabricClientGameTest {
    private static final int WHITE = 0xFFFFFF, ON = 0xFFD54F, KEY_H = 18;
    private static final int[][] SIZES = {{854, 480}, {1470, 956}};

    private ClientGameTestContext ctx;
    private TestSingleplayerContext world;
    private BufferedImage picture;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        TactileClient.simulate(IDLE);
        try (TestSingleplayerContext w = ctx.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            world = w;
            ctx.waitTicks(40);
            for (int[] size : SIZES) {
                ctx.getInput().resizeWindow(size[0], size[1]);
                ctx.waitTicks(5);
                selectedKey(size[0]);
                solidPanel(size[0]);
                keysThatAreOn(size[0]);
                finishing(size[0]);
            }
        } finally {
            ctx.getInput().resizeWindow(854, 480);
            TactileClient.simulate(null);
        }
    }

    private void hold(ControllerState s, int ticks) {
        TactileClient.simulate(s);
        ctx.waitTicks(ticks);
    }

    private void tap(Button b) {
        hold(press(b), 2);
        hold(IDLE, 10); // long enough for the pressed key to stop glowing
    }

    private void close() {
        hold(IDLE, 1);
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
    }

    private void take(String name) {
        try {
            picture = ImageIO.read(ctx.takeScreenshot("tactile-keyboard-" + name).toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The colour in the last picture at a GUI position. */
    private int at(int x, int y) {
        double scale = ctx.computeOnClient(mc -> (double) mc.getWindow().getWidth() / mc.getWindow().getGuiScaledWidth());
        return picture.getRGB((int) ((x + 0.5) * scale), (int) ((y + 0.5) * scale)) & 0xFFFFFF;
    }

    private static OnScreenKeyboard.Key key(OnScreenKeyboard.Kind kind) {
        return TactileClient.keyboardKeys().keys().stream().filter(k -> k.kind() == kind).findFirst().orElseThrow();
    }

    private int[] corner(OnScreenKeyboard.Key k) {
        int width = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
        int unit = Math.max(18, Math.min(30, (width - 24) / 10));
        return new int[]{width / 2 - unit * 5 + (int) Math.round(k.x() * unit), TactileClient.keyboardRows()[0] + 6 + k.row() * (KEY_H + 2)};
    }

    /** A key's own colour, clear of its label and its edges. */
    private int fill(OnScreenKeyboard.Key k) {
        int[] c = corner(k);
        return at(c[0] + 3, c[1] + 3);
    }

    private boolean outlined(OnScreenKeyboard.Key k) {
        int[] c = corner(k);
        return at(c[0] + 8, c[1] - 1) == WHITE && at(c[0] + 8, c[1] + KEY_H) == WHITE;
    }

    /** The creative search box: the keyboard covers part of the inventory under it. */
    private void solidPanel(int width) {
        world.getServer().runCommand("gamemode creative @a");
        ctx.waitFor(mc -> mc.player.isCreative());
        tap(Button.Y);
        for (int i = 0; i < 16 && !pointAtBox(); i++) tap(Button.RB);
        check(pointAtBox(), "R1 reaches the creative search tab");
        tap(Button.A);
        check(TactileClient.keyboardShown(), "A types in the creative search box");
        take("search-" + width);
        int middle = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth()) / 2, y = TactileClient.keyboardRows()[1] - 2;
        check(IntStream.range(middle - 140, middle + 140).allMatch(x -> at(x, y) == 0x15161A), "nothing shows through the keyboard");
        type();
        select(OnScreenKeyboard.Kind.SEND);
        tap(Button.A);
        putAway("the inventory");
        world.getServer().runCommand("gamemode survival @a");
        ctx.waitFor(mc -> !mc.player.isCreative());
    }

    /** Whether there is a text box, with the pointer put on it. */
    private boolean pointAtBox() {
        return ctx.computeOnClient(mc -> {
            var box = mc.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                    .filter(EditBox::isVisible).findFirst();
            box.ifPresent(b -> TactileClient.testMoveCursor(b.getX() + 5, b.getY() + 5));
            return box.isPresent();
        });
    }

    private void keysThatAreOn(int width) {
        tap(Button.DPAD_DOWN);
        while (TactileClient.keyboardKeys().selected().kind() != OnScreenKeyboard.Kind.CHAR) tap(Button.DPAD_UP);
        var shift = key(OnScreenKeyboard.Kind.SHIFT);
        var layer = key(OnScreenKeyboard.Kind.LAYER);
        take("off-" + width);
        for (var k : new OnScreenKeyboard.Key[]{shift, layer, key(OnScreenKeyboard.Kind.BACKSPACE)}) {
            check(luminance(brightest(k)) > 0.95, k.kind() + " has a white label, as it works");
            check(fill(k) != ON, k.kind() + " isn't lit");
        }
        hold(state(0, 0, 0, 0, 0, FULL, 0), 3);
        take("shift-" + width);
        check(fill(shift) == ON && fill(layer) != ON, "holding L2 lights Shift");
        hold(IDLE, 10);
        select(OnScreenKeyboard.Kind.SHIFT);
        for (int i = 0; i < 2; i++) {
            hold(press(Button.A), 1);
            hold(IDLE, 1);
        }
        ctx.waitTicks(10);
        check(TactileClient.keyboardKeys().capsLock(), "Shift twice is Caps");
        take("caps-" + width);
        check(fill(shift) == ON && outlined(shift), "Caps is lit, and still outlined while it's selected");
        tap(Button.A);
        check(fillNow("caps-off-" + width, shift) != ON, "Shift again turns it off");
        tap(Button.VIEW);
        check(fillNow("symbols-" + width, key(OnScreenKeyboard.Kind.LAYER)) == ON, "View lights ?123");
        tap(Button.VIEW);
        check(fillNow("letters-" + width, layer) != ON, "and View again puts it out");
        close();
    }

    private int fillNow(String name, OnScreenKeyboard.Key k) {
        take(name);
        return fill(k);
    }

    /** The brightest colour on a key: its label's. */
    private int brightest(OnScreenKeyboard.Key k) {
        int[] c = corner(k);
        int best = 0;
        for (int x = c[0] + 3; x < c[0] + 24; x++) {
            for (int y = c[1] + 4; y < c[1] + 14; y++) if (luminance(at(x, y)) > luminance(best)) best = at(x, y);
        }
        return best;
    }

    /** The blue key does what Menu does everywhere, and only signs and books have a key for a new line. */
    private void finishing(int width) {
        for (boolean menu : new boolean[]{false, true}) { // Menu last, which leaves a letter selected for the next test
            String how = width + (menu ? "-menu" : "-key");
            tap(Button.DPAD_DOWN);
            typeAndFinish("chat-" + how, menu, false);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null && mc.gui.hud.getChat().getRecentChat().getLast().equals("q")), "chat is sent");

            openBlock("oak_sign[rotation=8]");
            typeAndFinish("sign-" + how, menu, true);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "the sign is finished");

            world.getServer().runCommand("item replace entity @a weapon.mainhand with writable_book");
            openBlock("air");
            tap(Button.A);
            typeAndFinish("book-" + how, menu, true);
            putAway("a book");
            world.getServer().runCommand("clear @a");

            openBlock("anvil");
            world.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().containerMenu.getSlot(0).set(new ItemStack(Items.STICK)));
            ctx.waitTicks(5);
            check(pointAtBox(), "the anvil has a name box");
            tap(Button.A);
            typeAndFinish("anvil-" + how, menu, false);
            putAway("an anvil");

            openBlock("crafting_table");
            double[] book = ctx.computeOnClient(ControlsGameTest::recipeButton);
            ctx.runOnClient(mc -> TactileClient.testMoveCursor(book[0], book[1]));
            if (!ctx.computeOnClient(ControlsGameTest::recipeBookOpen)) tap(Button.A);
            check(pointAtRecipeSearch(), "the recipe book has a search box");
            tap(Button.A);
            typeAndFinish("recipes-" + how, menu, false);
            putAway("a crafting table");

            ctx.runOnClient(mc -> mc.gui.setScreen(new CommandBlockEditScreen(
                    new CommandBlockEntity(mc.player.blockPosition(), Blocks.COMMAND_BLOCK.defaultBlockState()))));
            ctx.waitTicks(12);
            check(pointAtBox(), "a command block has a command box");
            tap(Button.A);
            typeAndFinish("command-" + how, menu, false);
            putAway("a command block");
        }
    }

    /** Types q, a new line and q if there's a key for it, then presses Menu or the blue key. */
    private void typeAndFinish(String name, boolean menu, boolean lines) {
        check(TactileClient.keyboardShown(), "the keyboard is up for " + name);
        check(TactileClient.keyboardKeys().keys().stream().anyMatch(k -> k.kind() == OnScreenKeyboard.Kind.NEW_LINE) == lines,
                "New line is " + (lines ? "" : "not ") + "there for " + name);
        type();
        if (lines) {
            select(OnScreenKeyboard.Kind.NEW_LINE);
            tap(Button.A);
            type();
            take("new-line-" + name);
            check(fill(key(OnScreenKeyboard.Kind.NEW_LINE)) != fill(key(OnScreenKeyboard.Kind.SEND)), "New line and Done look different");
            String text = ctx.computeOnClient(mc -> GameParts.writtenText(mc.gui.screen()));
            check(text.equals("q\nq"), "New line starts the next line: " + text);
        } else {
            take("one-line-" + name);
        }
        if (!menu) select(OnScreenKeyboard.Kind.SEND);
        tap(menu ? Button.MENU : Button.A);
    }

    private void putAway(String what) {
        check(!TactileClient.keyboardShown() && ctx.computeOnClient(mc -> mc.gui.screen() != null), "the keyboard goes and " + what + " stays open");
        close();
    }

    private void type() {
        if (TactileClient.keyboardKeys().keys().stream().noneMatch(k -> k.text().equals("q"))) {
            select(OnScreenKeyboard.Kind.LAYER); // another test left the symbols up
            tap(Button.A);
        }
        for (int i = 0; !TactileClient.keyboardKeys().selected().text().equals("q"); i++) {
            if (i >= 40 || !TactileClient.keyboardShown()) check(false, "the D-pad gets to q, from " + TactileClient.keyboardKeys().selected());
            tap(TactileClient.keyboardKeys().selected().text().matches("[qwertyuiop]") ? Button.DPAD_LEFT : Button.DPAD_UP);
        }
        tap(Button.A);
    }

    private void select(OnScreenKeyboard.Kind kind) {
        for (int i = 0; TactileClient.keyboardKeys().selected().kind() != kind; i++) {
            if (i >= 40 || !TactileClient.keyboardShown()) check(false, "the D-pad gets to " + kind + ", from " + TactileClient.keyboardKeys().selected());
            tap(TactileClient.keyboardKeys().selected().row() == key(kind).row() ? Button.DPAD_RIGHT : Button.DPAD_DOWN);
        }
    }

    private void openBlock(String block) {
        world.getServer().runCommand("execute as @p at @s run fill ~-1 ~ ~1 ~1 ~2 ~3 air");
        world.getServer().runCommand("execute as @p at @s align xz run tp @s ~0.5 ~ ~0.5 0 " + (block.equals("air") ? -60 : 33));
        world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~2 " + block);
        ctx.waitTicks(6);
        hold(state(Button.LT_CLICK.bit, 0, 0, 0, 0, FULL, 0), 2);
        hold(IDLE, 8);
    }

    private boolean pointAtRecipeSearch() {
        return ctx.computeOnClient(mc -> {
            double[] box = GameParts.searchBox(mc.gui.screen());
            if (box != null) TactileClient.testMoveCursor(box[0], box[1]);
            return box != null;
        });
    }

    private static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(int rgb) {
        double sum = 0;
        double[] share = {0.0722, 0.7152, 0.2126};
        for (int i = 0; i < 3; i++) {
            double c = (rgb >> 8 * i & 0xFF) / 255.0;
            sum += share[i] * (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
        }
        return sum;
    }

    private void selectedKey(int width) {
        tap(Button.DPAD_DOWN);
        var send = key(OnScreenKeyboard.Kind.SEND);
        if (TactileClient.keyboardKeys().selected() == send) tap(Button.DPAD_UP); // from last time
        take("chat-" + width);
        var selected = TactileClient.keyboardKeys().selected();
        check(outlined(selected) && !outlined(send), "only the selected key has a white outline");
        check(contrast(WHITE, fill(selected)) >= 4.5, "its letter stands out: " + contrast(WHITE, fill(selected)));
        select(OnScreenKeyboard.Kind.SEND);
        take("send-" + width);
        check(outlined(send), "Send has it too once it's selected");
        check(contrast(WHITE, fill(send)) >= 4.5, "and stands out: " + contrast(WHITE, fill(send)));
        close();
    }
}

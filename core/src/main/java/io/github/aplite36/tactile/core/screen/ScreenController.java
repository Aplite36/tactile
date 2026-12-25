package io.github.aplite36.tactile.core.screen;

import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.core.device.Button;
import io.github.aplite36.tactile.core.device.ControllerState;
import io.github.aplite36.tactile.core.input.Control;
import io.github.aplite36.tactile.core.input.StickMath;

import java.util.List;

/**
 * The controller in menus and inventories, run once per rendered frame.
 *
 * <ul>
 *   <li>Left stick and D-pad select: slot to slot in inventories, button to button in menus.
 *       On a screen with nothing to select they move the cursor.</li>
 *   <li>Right trackpad is a mouse, and clicking it is a left click. Using it shows a cursor.</li>
 *   <li>A (or RT) picks up and places, or presses the selected button. X is a right click,
 *       Y a shift-click. B or Menu goes back. LB/RB change tabs. Right stick scrolls.</li>
 * </ul>
 */
public final class ScreenController {
    static final float STICK_SELECT = 0.5f;
    static final float STICK_RELEASE = 0.3f;
    /** How much the other axis has to win by before a held stick changes direction. */
    static final float DIAGONAL_MARGIN = 1.5f;
    static final long REPEAT_DELAY_MS = 350;
    static final long REPEAT_EVERY_MS = 110;
    static final float SCROLL_NOTCHES_PER_SECOND = 10;
    /** How fast a stick at full tilt moves the advancements map, in GUI pixels a second. */
    static final float MAP_SPEED = 260;
    /** Inputs that mean someone is using the controller (resting a thumb or gripping doesn't count). */
    static final int ACTIVE_BUTTONS = Button.KNOWN_BITS
            & ~(Button.R_STICK_TOUCH.bit | Button.L_STICK_TOUCH.bit | Button.R_PAD_TOUCH.bit
            | Button.L_PAD_TOUCH.bit | Button.R_GRIP.bit | Button.L_GRIP.bit);

    private final ScreenBridge screen;
    private TactileConfig config;

    private int wasDown;
    private boolean leftHeld, rightHeld;
    /** True while the trackpad is in charge and the cursor is shown. */
    private boolean pointer;
    private final TrackpadPointer pad = new TrackpadPointer();
    private int lastSeq = Integer.MIN_VALUE;
    private boolean stickEngaged;
    private ScreenBridge.Direction stickDir;
    /** The stick was already pushed when the screen opened (walking, say): wait for it to centre. */
    private boolean stickBlocked;
    /** The controller opened this screen: start with a slot or button selected. */
    private boolean snapPending;
    /** A, RT or a pad click was held when the screen opened: no clicking until all are let go. */
    private boolean clickBlocked;
    private boolean triggerWasDown;
    /** R2 is held in an inventory and is spreading a stack, or will as soon as it reaches another slot. */
    private Spread spread = Spread.OFF;
    /** The slot R2 was pressed on. */
    private ScreenBridge.Slot spreadFrom;

    private enum Spread {
        OFF,
        /** R2 has just picked the stack up: a tap ends here, moving to another slot starts the spread. */
        PICKED_UP,
        SPREADING
    }

    /** Where the trackpad cursor was before the selection took over a menu. */
    private double savedX = -1, savedY = -1;
    private ScreenBridge.Direction repeatDir;
    private long repeatAtMs;
    /** How many times the held direction has repeated. */
    private int repeats;
    private double scrollAccum;
    private final float[] shaped = new float[2];

    public ScreenController(ScreenBridge screen, TactileConfig config) {
        this.screen = screen;
        this.config = config;
    }

    public void setConfig(TactileConfig config) {
        this.config = config;
    }

    /** True while the trackpad is driving a visible cursor. */
    public boolean pointerMode() {
        return pointer;
    }

    public void frame(ControllerState s, double dtSeconds, long nowMs) {
        double dt = Math.min(Math.max(dtSeconds, 0), 0.1);
        int down = s.buttons();
        int pressed = down & ~wasDown;
        wasDown = down;
        List<ScreenBridge.Slot> slots = screen.slots();

        if (snapPending) {
            snapPending = false;
            if (!slots.isEmpty()) {
                // Start on an item slot, not on a tab or button that happens to be nearer.
                List<ScreenBridge.Slot> items = slots.stream().filter(ScreenBridge.Slot::item).toList();
                ScreenBridge.Slot nearest = nearestSlot(items.isEmpty() ? slots : items, screen.cursorX(), screen.cursorY());
                if (nearest != null) screen.moveCursor(nearest.centerX(), nearest.centerY());
            } else if (!screen.hasFocus()) {
                // Vanilla only focuses a button on open after keyboard use; do the same for the controller.
                screen.navigate(ScreenBridge.Direction.DOWN);
            }
        }

        double fromX = screen.cursorX(), fromY = screen.cursorY();
        boolean padMoved = trackpad(s, nowMs);
        boolean pointerOnly = slots.isEmpty() && (dpadDirection(s) != null || Math.hypot(s.leftStickX(), s.leftStickY()) >= STICK_POINTER_DEAD_ZONE)
                && screen.pointerOnly();
        boolean selected = select(s, pressed, nowMs, slots, pointerOnly);
        if ((!slots.isEmpty() || pointerOnly) && config.menus.stickPointer && freeStick(s, dt, slots)) selected = true;
        if (pointerOnly && selected) pointer = true;
        if (padMoved) pointer = true;
        else if ((pressed & Button.R_PAD_CLICK.bit) != 0) {
            // With the cursor parked off screen there's nothing under it to click.
            if (screen.cursorX() < 0) clickBlocked = true;
            else pointer = true;
        }
        if (spread != Spread.OFF) spreadAlong(slots, fromX, fromY);

        boolean triggerDown = s.rightTriggerValue() >= Control.pressPoint(config.triggerThreshold, triggerWasDown);
        boolean triggerPressed = triggerDown && !triggerWasDown;
        triggerWasDown = triggerDown;
        // Fresh input only: something held down (or drifting) mustn't keep the real mouse from taking over.
        if ((pressed & ACTIVE_BUTTONS) != 0 || padMoved || selected || triggerPressed) {
            screen.controllerActive();
        }

        if ((pressed & (Button.B.bit | Button.MENU.bit)) != 0) {
            releaseButtons();
            screen.back();
            return;
        }
        if ((pressed & Button.LB.bit) != 0) screen.switchTab(-1);
        if ((pressed & Button.RB.bit) != 0) screen.switchTab(1);

        // In a menu with no slots, A presses whatever the selection is on, as Enter does.
        boolean menuSelect = slots.isEmpty() && !pointer;
        if (menuSelect && !clickBlocked && (pressed & Button.A.bit) != 0) screen.activateFocused();
        boolean anyClick = s.pressed(Button.A) || s.pressed(Button.R_PAD_CLICK) || triggerDown;
        if (clickBlocked && !anyClick) clickBlocked = false;
        boolean wantLeft = !clickBlocked && (s.pressed(Button.R_PAD_CLICK)
                || (!menuSelect && (s.pressed(Button.A) || triggerDown)));
        if (wantLeft != leftHeld) {
            boolean byTrigger = wantLeft && triggerDown && !s.pressed(Button.A) && !s.pressed(Button.R_PAD_CLICK);
            if (byTrigger && !slots.isEmpty()) {
                pressToSpread(slots);
            } else {
                screen.mouseButton(0, wantLeft, false);
                spread = Spread.OFF;
            }
            leftHeld = wantLeft;
        }
        // X on a settings screen resets the selected row instead of right clicking.
        boolean ownsXY = menuSelect || screen.keepsXY();
        if (ownsXY && (pressed & Button.X.bit) != 0 && screen.reset()) xUsed = true;
        if (!s.pressed(Button.X)) xUsed = false;
        boolean wantRight = s.pressed(Button.X) && !xUsed;
        if (wantRight != rightHeld) {
            screen.mouseButton(1, wantRight, false);
            rightHeld = wantRight;
        }
        if ((pressed & Button.Y.bit) != 0 && !(ownsXY && screen.secondary())) {
            screen.mouseButton(0, true, true);
            screen.mouseButton(0, false, true);
        }

        if (screen.hasMap()) {
            moveMap(s, dt);
            return;
        }
        StickMath.shape(0, s.rightStickY(), 0.2f, 0.95f, 1.5f, shaped);
        scrollAccum += shaped[1] * SCROLL_NOTCHES_PER_SECOND * dt;
        while (Math.abs(scrollAccum) >= 1) {
            double n = Math.signum(scrollAccum);
            screen.scroll(n);
            screen.controllerActive();
            scrollAccum -= n;
        }
        if (shaped[1] == 0) scrollAccum = 0;
    }

    /** Either stick moves around the map. */
    private void moveMap(ControllerState s, double dt) {
        StickMath.shape(s.rightStickX(), s.rightStickY(), 0.2f, 0.95f, 1.5f, shaped);
        float x = shaped[0], y = shaped[1];
        if (stickBlocked) {
            if (Math.hypot(s.leftStickX(), s.leftStickY()) < STICK_RELEASE) stickBlocked = false;
        } else {
            StickMath.shape(s.leftStickX(), s.leftStickY(), 0.2f, 0.95f, 1.5f, shaped);
            x += shaped[0];
            y += shaped[1];
        }
        if (x == 0 && y == 0) return;
        screen.moveMap(clamp(x, -1, 1) * MAP_SPEED * dt, -clamp(y, -1, 1) * MAP_SPEED * dt);
        screen.controllerActive();
    }

    /**
     * R2 in an inventory. With a stack in hand it starts spreading, and the slot it's on counts
     * straight away. With an empty hand it picks the stack up, and spreads it once it moves on.
     */
    private void pressToSpread(List<ScreenBridge.Slot> slots) {
        boolean carrying = screen.carrying();
        spreadFrom = slotAt(slots, screen.cursorX(), screen.cursorY());
        // A and R2 are the same mouse button to Minecraft: without this, one right after the
        // other is a double-click, which gathers items instead of spreading them.
        screen.forgetClick();
        screen.mouseButton(0, true, false);
        screen.forgetClick();
        if (carrying) {
            spread = Spread.SPREADING;
            if (spreadFrom != null && spreadFrom.item()) screen.drag();
        } else {
            spread = spreadFrom != null && spreadFrom.item() && screen.carrying() ? Spread.PICKED_UP : Spread.OFF;
        }
    }

    /**
     * Minecraft only notices the slot the cursor is on once a frame, so a fast move would skip
     * slots: this stops at each one on the way.
     */
    private void spreadAlong(List<ScreenBridge.Slot> slots, double fromX, double fromY) {
        double toX = screen.cursorX(), toY = screen.cursorY();
        if (toX == fromX && toY == fromY) return;
        // The D-pad goes from slot to slot, so it hasn't passed over anything in between.
        int steps = repeatDir != null ? 1 : (int) Math.max(1, Math.ceil(Math.hypot(toX - fromX, toY - fromY) / 2));
        ScreenBridge.Slot last = slotAt(slots, fromX, fromY);
        boolean moved = false;
        for (int i = 1; i <= steps; i++) {
            double x = fromX + (toX - fromX) * i / steps, y = fromY + (toY - fromY) * i / steps;
            ScreenBridge.Slot over = slotAt(slots, x, y);
            if (over == null || !over.item() || over.equals(last)) continue;
            last = over;
            if (spread == Spread.PICKED_UP) {
                if (over.equals(spreadFrom)) continue;
                // Let go and press again where it started: now there's a stack in hand to spread.
                screen.moveCursor(spreadFrom.centerX(), spreadFrom.centerY());
                screen.mouseButton(0, false, false);
                screen.forgetClick();
                screen.mouseButton(0, true, false);
                screen.forgetClick();
                screen.drag();
                spread = Spread.SPREADING;
            }
            screen.moveCursor(x, y);
            screen.drag();
            moved = true;
        }
        if (moved) screen.moveCursor(toX, toY);
    }

    /** Moves the cursor like a laptop trackpad. Returns true if it moved. */
    private boolean trackpad(ControllerState s, long nowMs) {
        // Frames come faster than controller reports: only feed the pointer new samples.
        if (s.seq() == lastSeq) return false;
        lastSeq = s.seq();
        double px = s.rightPadXShare(), py = 1 - s.rightPadYShare(); // the pointer wants y up-positive
        if (config.menus.trackpadInvertY) py = 1 - py;
        double[] move = pad.sample(s.pressed(Button.R_PAD_TOUCH), px, py, nowMs);
        if (move == null) return false;
        double scale = screen.width() * config.menus.trackpadSpeed * TactileConfig.PAD_BASE;
        double fromX = screen.cursorX(), fromY = screen.cursorY();
        if (fromX < 0 || fromY < 0) {
            // The cursor was parked off screen while selecting: carry on from where it was.
            fromX = savedX >= 0 ? savedX : screen.width() / 2.0;
            fromY = savedY >= 0 ? savedY : screen.height() / 2.0;
        }
        double x = clamp(fromX + move[0] * scale, 0, screen.width() - 1);
        double y = clamp(fromY + move[1] * scale, 0, screen.height() - 1);
        if (x == fromX && y == fromY) return false;
        screen.moveCursor(x, y);
        // A tick each time the pointer crosses onto another slot, as the stick gives.
        List<ScreenBridge.Slot> slots = screen.slots();
        ScreenBridge.Slot over = slots.isEmpty() ? null : slotAt(slots, x, y);
        if (over != null && !over.equals(padSlot)) screen.slotTick();
        padSlot = over;
        return true;
    }

    private ScreenBridge.Slot padSlot;
    private boolean xUsed;

    /** Pointer speed at full stick, in GUI pixels a second. */
    static final double STICK_POINTER_SPEED = 240;
    /** Share of that speed while over a slot, so it's easy to stop on one. */
    static final double SLOT_SLOWDOWN = 0.45;
    static final double STICK_POINTER_DEAD_ZONE = 0.15;
    /** How far one D-pad press moves the cursor on a screen with nothing to select: half a slot. */
    static final double POINTER_STEP = 9;

    /**
     * Left stick in an inventory: moves the pointer freely, like console editions, slowing down
     * over slots. Returns true if it moved.
     */
    private boolean freeStick(ControllerState s, double dt, List<ScreenBridge.Slot> slots) {
        float sx = s.leftStickX(), sy = s.leftStickY();
        double mag = Math.hypot(sx, sy);
        if (stickBlocked) {
            if (mag >= STICK_RELEASE) return false;
            stickBlocked = false;
        }
        if (mag < STICK_POINTER_DEAD_ZONE || dt <= 0) return false;
        double shaped = Math.pow((Math.min(1, mag) - STICK_POINTER_DEAD_ZONE) / (1 - STICK_POINTER_DEAD_ZONE), 1.6);
        double fromX = screen.cursorX(), fromY = screen.cursorY();
        if (fromX < 0 || fromY < 0) {
            fromX = savedX >= 0 ? savedX : screen.width() / 2.0;
            fromY = savedY >= 0 ? savedY : screen.height() / 2.0;
        }
        double speed = STICK_POINTER_SPEED * config.menus.stickPointerSpeed * shaped;
        if (slotAt(slots, fromX, fromY) != null) speed *= SLOT_SLOWDOWN;
        double x = clamp(fromX + sx / mag * speed * dt, 0, screen.width() - 1);
        double y = clamp(fromY - sy / mag * speed * dt, 0, screen.height() - 1);
        if (x == fromX && y == fromY) return false;
        pointer = false;
        screen.moveCursor(x, y);
        ScreenBridge.Slot over = slotAt(slots, x, y);
        if (over != null && !over.equals(padSlot)) screen.slotTick();
        padSlot = over;
        return true;
    }

    /** D-pad or left stick: step to the next slot or button. Returns true if it stepped. */
    private boolean select(ControllerState s, int pressed, long nowMs, List<ScreenBridge.Slot> slots, boolean pointerOnly) {
        ScreenBridge.Direction dir = dpadDirection(s);
        // The stick selects too, unless it moves the inventory pointer or the map.
        if (dir == null && !((!slots.isEmpty() || pointerOnly) && config.menus.stickPointer) && !screen.hasMap()) dir = stickDirection(s);
        if (dir == null) {
            repeatDir = null;
            return false;
        }
        boolean fresh = (pressed & Button.DPAD_BITS) != 0 || dir != repeatDir;
        if (fresh) {
            repeatDir = dir;
            repeatAtMs = nowMs + REPEAT_DELAY_MS;
            repeats = 0;
        } else if (nowMs >= repeatAtMs) {
            repeatAtMs = nowMs + REPEAT_EVERY_MS;
            repeats++;
        } else {
            return false;
        }

        boolean wasPointer = pointer;
        pointer = false;
        if (slots.isEmpty() && !pointerOnly) {
            if (wasPointer && screen.cursorX() >= 0) {
                savedX = screen.cursorX();
                savedY = screen.cursorY();
                screen.clearHover();
            }
            if (repeats == 0) screen.navigate(dir);
            else screen.navigateHeld(dir, repeats);
            screen.slotTick();
            pointerOnly = screen.pointerOnly();
            if (!pointerOnly) return true;
        }
        if (pointerOnly) {
            double fromX = screen.cursorX(), fromY = screen.cursorY();
            if (fromX < 0 || fromY < 0) {
                fromX = savedX >= 0 ? savedX : screen.width() / 2.0;
                fromY = savedY >= 0 ? savedY : screen.height() / 2.0;
            }
            int dx = dir == ScreenBridge.Direction.LEFT ? -1 : dir == ScreenBridge.Direction.RIGHT ? 1 : 0;
            int dy = dir == ScreenBridge.Direction.UP ? -1 : dir == ScreenBridge.Direction.DOWN ? 1 : 0;
            screen.moveCursor(clamp(fromX + dx * POINTER_STEP, 0, screen.width() - 1), clamp(fromY + dy * POINTER_STEP, 0, screen.height() - 1));
            pointer = true;
            return true;
        }
        double x = screen.cursorX(), y = screen.cursorY();
        ScreenBridge.Slot here = slotAt(slots, x, y);
        if (here != null && !here.item() && (dir == ScreenBridge.Direction.UP || dir == ScreenBridge.Direction.DOWN)) {
            double scrolled = screen.scrollList(dir);
            if (scrolled != 0) {
                // The row we were on has moved: step on from where it is now.
                slots = screen.slots();
                y -= scrolled;
            }
        }
        // Coming off the trackpad between slots: the first step lands on the nearest slot.
        ScreenBridge.Slot next = here == null ? nearestSlot(slots, x, y) : nextSlot(slots, x, y, dir);
        if (next != null) {
            screen.moveCursor(next.centerX(), next.centerY());
            screen.slotTick();
        }
        return true;
    }

    private static ScreenBridge.Direction dpadDirection(ControllerState s) {
        if (s.pressed(Button.DPAD_UP)) return ScreenBridge.Direction.UP;
        if (s.pressed(Button.DPAD_DOWN)) return ScreenBridge.Direction.DOWN;
        if (s.pressed(Button.DPAD_LEFT)) return ScreenBridge.Direction.LEFT;
        if (s.pressed(Button.DPAD_RIGHT)) return ScreenBridge.Direction.RIGHT;
        return null;
    }

    private ScreenBridge.Direction stickDirection(ControllerState s) {
        float x = s.leftStickX(), y = s.leftStickY();
        double mag = Math.hypot(x, y);
        if (stickBlocked) {
            if (mag >= STICK_RELEASE) return null;
            stickBlocked = false;
        }
        stickEngaged = mag >= (stickEngaged ? STICK_RELEASE : STICK_SELECT);
        if (!stickEngaged) {
            stickDir = null;
            return null;
        }
        boolean horizontal = Math.abs(x) > Math.abs(y);
        // Near a diagonal, keep the current axis until the other one clearly wins, so noise
        // around 45 degrees doesn't count as a stream of new presses.
        if (stickDir != null) {
            boolean wasHorizontal = stickDir == ScreenBridge.Direction.LEFT || stickDir == ScreenBridge.Direction.RIGHT;
            if (wasHorizontal && Math.abs(y) < Math.abs(x) * DIAGONAL_MARGIN + 0.0001) horizontal = true;
            else if (!wasHorizontal && Math.abs(x) < Math.abs(y) * DIAGONAL_MARGIN + 0.0001) horizontal = false;
        }
        if (horizontal) stickDir = x > 0 ? ScreenBridge.Direction.RIGHT : ScreenBridge.Direction.LEFT;
        else stickDir = y > 0 ? ScreenBridge.Direction.UP : ScreenBridge.Direction.DOWN;
        return stickDir;
    }

    /** The closest slot in a direction, favouring ones straight ahead over diagonal ones. */
    static ScreenBridge.Slot nextSlot(List<ScreenBridge.Slot> slots, double x, double y, ScreenBridge.Direction d) {
        ScreenBridge.Slot best = null;
        double bestCost = Double.MAX_VALUE;
        for (ScreenBridge.Slot slot : slots) {
            double dx = slot.centerX() - x, dy = slot.centerY() - y;
            double along = switch (d) {
                case UP -> -dy;
                case DOWN -> dy;
                case LEFT -> -dx;
                case RIGHT -> dx;
            };
            double across = (d == ScreenBridge.Direction.UP || d == ScreenBridge.Direction.DOWN) ? Math.abs(dx) : Math.abs(dy);
            if (along < 4) continue;
            double cost = along + across * 2.5;
            if (cost < bestCost) {
                bestCost = cost;
                best = slot;
            }
        }
        return best;
    }

    static ScreenBridge.Slot nearestSlot(List<ScreenBridge.Slot> slots, double x, double y) {
        ScreenBridge.Slot best = null;
        double bestDist = Double.MAX_VALUE;
        for (ScreenBridge.Slot slot : slots) {
            double d = Math.hypot(slot.centerX() - x, slot.centerY() - y);
            if (d < bestDist) {
                bestDist = d;
                best = slot;
            }
        }
        return best;
    }

    private static ScreenBridge.Slot slotAt(List<ScreenBridge.Slot> slots, double x, double y) {
        for (ScreenBridge.Slot slot : slots) if (slot.contains(x, y)) return slot;
        return null;
    }

    /** Lets go of held mouse buttons, e.g. when the screen closes. */
    public void releaseButtons() {
        if (leftHeld) screen.mouseButton(0, false, false);
        if (rightHeld) screen.mouseButton(1, false, false);
        leftHeld = rightHeld = false;
        spread = Spread.OFF;
    }

    /**
     * Called when a new screen opens. Buttons already held don't count as fresh presses. If the
     * controller opened it, an inventory starts with a slot selected.
     */
    public void reset(ControllerState s) {
        leftHeld = rightHeld = false;
        spread = Spread.OFF;
        xUsed = s.pressed(Button.X);
        wasDown = s.buttons();
        pointer = false;
        pad.reset();
        lastSeq = Integer.MIN_VALUE;
        stickEngaged = false;
        stickDir = null;
        triggerWasDown = s.rightTriggerValue() >= config.triggerThreshold;
        clickBlocked = s.pressed(Button.A) || s.pressed(Button.R_PAD_CLICK) || triggerWasDown;
        savedX = savedY = -1;
        stickBlocked = Math.hypot(s.leftStickX(), s.leftStickY()) >= STICK_RELEASE;
        snapPending = (s.buttons() & ACTIVE_BUTTONS) != 0;
        // A D-pad direction already held counts as used until it's let go.
        repeatDir = dpadDirection(s);
        repeatAtMs = Long.MAX_VALUE;
        scrollAccum = 0;
    }

    /**
     * The controller opened this screen, though its button may be up again by the time it shows
     * (servers take a moment): start with a slot or button selected.
     */
    public void startSelected() {
        snapPending = true;
    }

    /** Back from typing in an inventory's search box: the pointer stays there, by the results. */
    public void keepPointer() {
        snapPending = false;
    }

    /** Selects the first button once there's one to select, on a screen that opens with none ready. */
    public void selectFirst() {
        screen.controllerActive();
        screen.clearHover();
        screen.navigate(ScreenBridge.Direction.DOWN);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

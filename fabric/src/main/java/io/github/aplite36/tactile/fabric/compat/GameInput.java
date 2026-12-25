package io.github.aplite36.tactile.fabric.compat;

import com.mojang.blaze3d.platform.InputConstants;
//? if <1.21.9
//import io.github.aplite36.tactile.fabric.compat.old.OldInput;
import io.github.aplite36.tactile.fabric.mixin.KeyboardHandlerAccessor;
import io.github.aplite36.tactile.fabric.mixin.MouseHandlerAccessor;
//? if >=26.3 {
import io.github.aplite36.tactile.fabric.mixin.TextInputManagerAccessor;
//?} else {
/*import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
*///?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
//? if >=26.3 {
import org.lwjgl.sdl.SDLKeycode;
import org.lwjgl.sdl.SDLMouse;
//?} else {
/*import org.lwjgl.glfw.GLFW;
*///?}

/**
 * Sends keys, text and mouse events into the game as if they came from real ones, and shows or hides
 * the system pointer. Minecraft reads input through SDL from 26.3 and through GLFW before that.
 */
public final class GameInput {
    private GameInput() {
    }

    /** Presses and releases one of the {@link InputConstants} keys. */
    public static void tap(int key) {
        Minecraft mc = Minecraft.getInstance();
        long window = mc.getWindow().handle();
        KeyboardHandlerAccessor keyboard = (KeyboardHandlerAccessor) mc.keyboardHandler;
        // Enter shows what's selected from 26.4. Before that only the arrow keys and Tab did.
        //? if <26.4
        /*if (key == InputConstants.KEY_RETURN && mc.gui.screen() != null) mc.setLastInputType(net.minecraft.client.InputType.KEYBOARD_ARROW);*/
        //? if >=1.21.9 {
        keyboard.tactile$keyPress(window, InputConstants.PRESS, event(key));
        keyboard.tactile$keyPress(window, InputConstants.RELEASE, event(key));
        //?} else {
        /*OldInput.press(keyboard, window, InputConstants.PRESS, event(key));
        OldInput.press(keyboard, window, InputConstants.RELEASE, event(key));
        *///?}
    }

    /** Holds Space on the credits, which speeds them up, or lets go of it. */
    public static void holdSpace(net.minecraft.client.gui.screens.WinScreen credits, boolean down) {
        //? if >=1.21.9 {
        if (down) credits.keyPressed(event(InputConstants.KEY_SPACE));
        else credits.keyReleased(event(InputConstants.KEY_SPACE));
        //?} else {
        /*if (down) credits.keyPressed(InputConstants.KEY_SPACE, 0, 0);
        else credits.keyReleased(InputConstants.KEY_SPACE, 0, 0);
        *///?}
    }

    private static KeyEvent event(int key) {
        //? if >=26.4 {
        return new KeyEvent(key, keycode(key), 0, false);
        //?} elif >=26.3 {
        /*return new KeyEvent(key, keycode(key), 0);
        *///?} else {
        /*return new KeyEvent(key, 0, 0);
        *///?}
    }

    //? if >=26.3 {
    /** InputConstants has SDL's scancodes; an event also carries the keycode. */
    private static int keycode(int key) {
        return switch (key) {
            case InputConstants.KEY_UP -> SDLKeycode.SDLK_UP;
            case InputConstants.KEY_DOWN -> SDLKeycode.SDLK_DOWN;
            case InputConstants.KEY_LEFT -> SDLKeycode.SDLK_LEFT;
            case InputConstants.KEY_RIGHT -> SDLKeycode.SDLK_RIGHT;
            case InputConstants.KEY_RETURN -> SDLKeycode.SDLK_RETURN;
            case InputConstants.KEY_ESCAPE -> SDLKeycode.SDLK_ESCAPE;
            case InputConstants.KEY_SPACE -> SDLKeycode.SDLK_SPACE;
            case InputConstants.KEY_TAB -> SDLKeycode.SDLK_TAB;
            case InputConstants.KEY_BACKSPACE -> SDLKeycode.SDLK_BACKSPACE;
            case InputConstants.KEY_PAGEUP -> SDLKeycode.SDLK_PAGEUP;
            case InputConstants.KEY_PAGEDOWN -> SDLKeycode.SDLK_PAGEDOWN;
            default -> throw new IllegalArgumentException("No keycode for key " + key);
        };
    }
    //?}

    public static void type(String text) {
        Minecraft mc = Minecraft.getInstance();
        long window = mc.getWindow().handle();
        KeyboardHandlerAccessor keyboard = (KeyboardHandlerAccessor) mc.keyboardHandler;
        //? if >=1.21.9 {
        text.codePoints().forEach(c -> keyboard.tactile$charTyped(window, character(c)));
        //?} else
        /*text.codePoints().forEach(c -> OldInput.type(keyboard, window, character(c)));*/
    }

    private static CharacterEvent character(int codepoint) {
        //? if >=26.1 {
        return new CharacterEvent(codepoint);
        //?} else {
        /*return new CharacterEvent(codepoint, 0);
        *///?}
    }

    /** Moves the game's idea of the mouse, in window coordinates. The system pointer stays put. */
    public static void moveMouse(double x, double y) {
        Minecraft mc = Minecraft.getInstance();
        MouseHandlerAccessor mouse = (MouseHandlerAccessor) mc.mouseHandler;
        //? if >=26.3 {
        mouse.tactile$onMove(mc.getWindow().handle(), x, y, 0, 0);
        //?} else {
        /*mouse.tactile$onMove(mc.getWindow().handle(), x, y);
        *///?}
    }

    /** Presses or releases the left mouse button, or the right one. */
    public static void mouseButton(boolean right, boolean down, boolean shift) {
        Minecraft mc = Minecraft.getInstance();
        MouseButtonInfo info = new MouseButtonInfo(right ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT, shift ? InputConstants.MOD_SHIFT : 0);
        MouseHandlerAccessor mouse = (MouseHandlerAccessor) mc.mouseHandler;
        int action = down ? InputConstants.PRESS : InputConstants.RELEASE;
        //? if >=1.21.9 {
        mouse.tactile$onButton(mc.getWindow().handle(), info, action);
        //?} else
        /*OldInput.press(mouse, mc.getWindow().handle(), info, action);*/
    }

    /** Tells the screen the pointer moved with the left button held. */
    public static void drag(Screen screen, double x, double y) {
        MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        //? if >=1.21.9 {
        screen.mouseDragged(event, 0, 0);
        //?} else
        /*screen.mouseDragged(event.x(), event.y(), event.button(), 0, 0);*/
    }

    public static void scroll(double notches) {
        Minecraft mc = Minecraft.getInstance();
        ((MouseHandlerAccessor) mc.mouseHandler).tactile$onScroll(mc.getWindow().handle(), 0.0, notches);
    }

    public static boolean pointerVisible() {
        //? if >=26.3 {
        return SDLMouse.SDL_CursorVisible();
        //?} else {
        /*return pointerMode() != GLFW.GLFW_CURSOR_HIDDEN;
        *///?}
    }

    public static void hidePointer() {
        //? if >=26.3 {
        SDLMouse.SDL_HideCursor();
        //?} else {
        /*// "Disabled" is the game holding the mouse to turn the camera: leave that alone.
        if (pointerMode() == GLFW.GLFW_CURSOR_NORMAL) setPointerMode(GLFW.GLFW_CURSOR_HIDDEN);
        *///?}
    }

    public static void showPointer() {
        //? if >=26.3 {
        SDLMouse.SDL_ShowCursor();
        //?} else {
        /*if (pointerMode() == GLFW.GLFW_CURSOR_HIDDEN) setPointerMode(GLFW.GLFW_CURSOR_NORMAL);
        *///?}
    }

    /** What the game says is being typed in, or null. Mods report their own text boxes here too. */
    public static Object typingIn() {
        //? if >=26.3 {
        return ((TextInputManagerAccessor) Minecraft.getInstance().textInputManager()).tactile$getOwner();
        //?} else {
        /*return textFocusScreen != null && textFocusScreen == Minecraft.getInstance().gui.screen() ? textFocus : null;
        *///?}
    }

    //? if <26.3 {
    /*private static GuiEventListener textFocus;
    private static Screen textFocusScreen;

    public static void noteTextFocus(GuiEventListener element, boolean focused) {
        if (!focused && element != textFocus) return;
        textFocus = focused ? element : null;
        textFocusScreen = focused ? Minecraft.getInstance().gui.screen() : null;
    }

    private static int pointerMode() {
        return GLFW.glfwGetInputMode(Minecraft.getInstance().getWindow().handle(), GLFW.GLFW_CURSOR);
    }

    private static void setPointerMode(int mode) {
        GLFW.glfwSetInputMode(Minecraft.getInstance().getWindow().handle(), GLFW.GLFW_CURSOR, mode);
    }
    *///?}
}

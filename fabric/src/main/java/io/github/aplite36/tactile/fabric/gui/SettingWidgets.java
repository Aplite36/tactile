package io.github.aplite36.tactile.fabric.gui;

import io.github.aplite36.tactile.core.config.Presets;
import io.github.aplite36.tactile.core.config.TactileConfig;
import io.github.aplite36.tactile.fabric.TactileClient;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/** The individual settings, shared by the settings sections, the quick menu and first-run setup. */
final class SettingWidgets {
    private SettingWidgets() {
    }

    static Component label(String key) {
        return Component.translatable("tactile_controller.option." + key);
    }

    static Rows.Choice<TactileConfig.SprintMode> sprintMode(TactileConfig.Movement m) {
        return help("sprint", new Rows.Choice<>(label("sprint"), List.of(TactileConfig.SprintMode.values()), m.sprintMode,
                v -> Component.translatable("tactile_controller.sprint." + v.name().toLowerCase(Locale.ROOT)), v -> m.sprintMode = v).def(DEFAULTS.movement.sprintMode));
    }

    static Rows.Choice<TactileConfig.SneakMode> sneakMode(TactileConfig.Movement m) {
        return help("sneak", new Rows.Choice<>(label("sneak"), List.of(TactileConfig.SneakMode.values()), m.sneakMode,
                v -> Component.translatable("tactile_controller.sneak." + v.name().toLowerCase(Locale.ROOT)), v -> m.sneakMode = v).def(DEFAULTS.movement.sneakMode));
    }

    /** A fresh config, for what each setting starts as. */
    static final TactileConfig DEFAULTS = new TactileConfig();

    static Rows.Toggle gyro(TactileConfig c) {
        return new Rows.Toggle(label("gyro"), c.gyro.enabled, v -> c.gyro.enabled = v).def(DEFAULTS.gyro.enabled);
    }

    static Rows.Choice<TactileConfig.GyroMode> gyroMode(TactileConfig c) {
        return new Rows.Choice<>(label("gyro_mode"), List.of(TactileConfig.GyroMode.values()), c.gyro.mode,
                v -> Component.translatable("tactile_controller.gyro_mode." + v.name().toLowerCase(Locale.ROOT)), v -> c.gyro.mode = v).def(DEFAULTS.gyro.mode);
    }

    /** Adds the setting's explanation, tactile.help.key, if there is one. */
    static <T extends Rows.Row> T help(String key, T row) {
        String text = "tactile_controller.help." + key;
        if (net.minecraft.locale.Language.getInstance().has(text)) row.help(() -> Component.translatable(text));
        return row;
    }

    /** Grip strength as a percentage: 100% is as designed, 200% is twice as strong. Stored in dB. */
    static Rows.Slider hapticStrength(TactileConfig c) {
        Rows.Slider row = new Rows.Slider(label("haptic_strength"), 0.25, 2, 0.05, Math.pow(10, c.haptics.overallDb / 20), v -> {
            c.haptics.overallDb = Math.clamp((float) (20 * Math.log10(v)), -12f, 6f);
            TactileClient.previewHaptics();
        }, SettingWidgets::percent).onSelect(TactileClient::previewHaptics).def(1);
        row.active = !c.haptics.off;
        return help("haptic_strength", row);
    }

    /** Off, Light or Everything. Custom is there too when the effects were picked by hand, so stepping past it loses nothing. */
    static Rows.Choice<TactileConfig.HapticAmount> hapticAmount(TactileConfig c, Runnable changed) {
        List<String> groups = effectGroups();
        var haptics = c.haptics;
        java.util.Map<String, Boolean> picked = new java.util.HashMap<>();
        for (String n : groups) picked.put(n, haptics.group(n).on);
        List<TactileConfig.HapticAmount> amounts = new java.util.ArrayList<>(List.of(TactileConfig.HapticAmount.OFF,
                TactileConfig.HapticAmount.LIGHT, TactileConfig.HapticAmount.FULL));
        if (haptics.pickedAmount(groups) == TactileConfig.HapticAmount.CUSTOM) amounts.add(TactileConfig.HapticAmount.CUSTOM);
        Rows.Choice<TactileConfig.HapticAmount> row = new Rows.Choice<>(label("haptic_amount"), amounts, haptics.amount(groups),
                v -> Component.translatable("tactile_controller.haptic_amount." + v.name().toLowerCase(Locale.ROOT)), v -> {
            haptics.setAmount(groups, v);
            if (v == TactileConfig.HapticAmount.CUSTOM) picked.forEach((n, on) -> haptics.group(n).on = on);
            changed.run();
        }).def(TactileConfig.HapticAmount.LIGHT);
        return row.help(() -> Component.translatable("tactile_controller.help.haptic_amount." + haptics.amount(groups).name().toLowerCase(Locale.ROOT)));
    }

    /** The effect groups to pick from. Nearby sounds are left out: they have a setting of their own. */
    static List<String> effectGroups() {
        return TactileClient.haptics().library().groups().stream()
                .filter(n -> !io.github.aplite36.tactile.fabric.FabricHaptics.CUES_GROUP.equals(n)).toList();
    }

    static Rows.Toggle nearbySounds(TactileConfig c) {
        Rows.Toggle row = toggle("sound_cues", c.haptics.soundCues, v -> {
            c.haptics.soundCues = v;
            if (v) TactileClient.previewGroup(io.github.aplite36.tactile.fabric.FabricHaptics.CUES_GROUP);
        }).def(DEFAULTS.haptics.soundCues);
        row.active = !c.haptics.off;
        return row;
    }

    /** Turning and tilting together. Tilting keeps its share, which Advanced can change. */
    static Rows.Slider lookSpeed(TactileConfig.Camera cam) {
        float share = cam.pitchSpeed / cam.yawSpeed;
        return slider("look_speed", 0.2, 3, 0.05, cam.yawSpeed / DEFAULTS.camera.yawSpeed, v -> {
            cam.yawSpeed = v * DEFAULTS.camera.yawSpeed;
            cam.pitchSpeed = cam.yawSpeed * share;
        }, SettingWidgets::percent).def(1);
    }

    /** Tilting next to turning, where 100% is the usual balance of the two. */
    static Rows.Slider upDownSpeed(TactileConfig.Camera cam) {
        float usual = DEFAULTS.camera.pitchSpeed / DEFAULTS.camera.yawSpeed;
        return slider("up_down_speed", 0.2, 2, 0.05, cam.pitchSpeed / cam.yawSpeed / usual,
                v -> cam.pitchSpeed = cam.yawSpeed * usual * v, SettingWidgets::percent).def(1);
    }

    /** Off at the left, then how fast the turn gets once it has built up. */
    static Rows.Slider speedUp(TactileConfig.Camera cam) {
        return slider("speed_up", 1, 4, 0.1, cam.acceleration ? cam.accelerationMax : 1, v -> {
            cam.acceleration = v > 1.001;
            if (cam.acceleration) cam.accelerationMax = v;
        }, v -> v < 1.001 ? Component.translatable("tactile_controller.off").getString() : percent(v)).def(1);
    }

    /** The curve, as a share of the usual one: straight at 0%, which is Off. */
    static Rows.Slider steadyAim(TactileConfig.Camera cam) {
        float usual = DEFAULTS.camera.curve - 1;
        return slider("curve", 0, 3, 0.1, (cam.curve - 1) / usual, v -> cam.curve = 1 + v * usual,
                v -> v < 0.001 ? Component.translatable("tactile_controller.off").getString() : percent(v)).def(1);
    }

    enum GameHints { OFF, LEFT, RIGHT }

    /** Hints while playing: off, or which side they're on. */
    static Rows.Choice<GameHints> gameHints(TactileConfig.Menus m) {
        GameHints now = !m.hudHints ? GameHints.OFF : m.hudHintsSide == TactileConfig.HintSide.LEFT ? GameHints.LEFT : GameHints.RIGHT;
        return help("hud_hints", new Rows.Choice<>(label("hud_hints"), List.of(GameHints.values()), now,
                v -> Component.translatable(v == GameHints.OFF ? "tactile_controller.off" : "tactile_controller.hint_side." + v.name().toLowerCase(Locale.ROOT)), v -> {
            m.hudHints = v != GameHints.OFF;
            if (v != GameHints.OFF) m.hudHintsSide = v == GameHints.LEFT ? TactileConfig.HintSide.LEFT : TactileConfig.HintSide.RIGHT;
        }).def(GameHints.OFF));
    }

    static Rows.Slider slider(String key, double min, double max, double step, double current,
                              java.util.function.Consumer<Float> set, java.util.function.DoubleFunction<String> format) {
        return help(key, new Rows.Slider(label(key), min, max, step, current, set, format));
    }

    static Rows.Toggle toggle(String key, boolean current, java.util.function.Consumer<Boolean> set) {
        return help(key, new Rows.Toggle(label(key), current, set));
    }

    static Rows.Choice<Presets.Layout> layout(TactileConfig c) {
        Presets.Layout now = Presets.Layout.of(c);
        return new Rows.Choice<>(label("preset"), List.of(Presets.Layout.STANDARD, Presets.Layout.SNEAK_ON_B), now,
                v -> Component.translatable("tactile_controller.preset." + v.name().toLowerCase(Locale.ROOT)), v -> v.apply(c))
                .placeholderIfNone(now, Component.translatable("tactile_controller.preset.custom")).help(() -> about("tactile_controller.preset.", Presets.Layout.of(c)));
    }

    static Rows.Choice<Presets.BackButtons> backButtons(TactileConfig c) {
        Presets.BackButtons now = Presets.BackButtons.of(c);
        return new Rows.Choice<>(label("back_buttons"),
                List.of(Presets.BackButtons.NONE, Presets.BackButtons.JUMP_AND_SNEAK, Presets.BackButtons.HOTBAR), now,
                v -> Component.translatable("tactile_controller.back_preset." + v.name().toLowerCase(Locale.ROOT)), v -> v.apply(c))
                .placeholderIfNone(now, Component.translatable("tactile_controller.preset.custom")).help(() -> about("tactile_controller.back_preset.", Presets.BackButtons.of(c)));
    }

    /** What a ready-made choice does, or that the buttons were changed by hand. */
    private static Component about(String prefix, Enum<?> now) {
        String key = now == null ? "" : prefix + now.name().toLowerCase(Locale.ROOT) + ".about";
        return Component.translatable(net.minecraft.locale.Language.getInstance().has(key) ? key : "tactile_controller.help.custom_buttons");
    }

    static String percent(double v) {
        return Math.round(v * 100) + "%";
    }
}

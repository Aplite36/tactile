package io.github.aplite36.tactile.core.haptics.grip;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Decides which effect a game sound becomes, following each effect's "when" in effects.json:
 * your own sounds (steps, hits, falls) by being close, other people's door sounds and mobs
 * as accessibility cues, and so on. Pure logic: the game side says what's happening around
 * the player in a {@link Context}.
 */
public final class GripRouter {
    /** Your own sounds play at your feet or eyes: anything this close counts as yours. */
    static final double OWN = 2.0;
    /** Blocks you can reach: breaking and placing within this are yours. */
    static final double REACH = 6.0;
    /** Mob steps further than this aren't cued. */
    static final double STEP_RANGE = 12.0;
    /** Thunder this far away counts as distance 1. */
    static final double THUNDER_FAR = 160.0;
    /** Explosions fade over this many blocks. */
    static final double EXPLOSION_RANGE = 48.0;
    /** XP pickups closer together than this count as a run. */
    static final long XP_RUN_MS = 1500;

    /** A sound the game started. Position is relative to the player's eyes; NaN when it has none. */
    public record Sound(String id, double dx, double dy, double dz, float volume, float pitch, long nowMs) {
        boolean placed() {
            return !Double.isNaN(dx);
        }

        double distance() {
            return placed() ? Math.sqrt(dx * dx + dy * dy + dz * dz) : 0;
        }
    }

    /** What the player is doing, as the game side sees it. */
    public record Context(float yawDeg, boolean mining, boolean gliding, boolean inMinecart, boolean onHorse,
                          boolean inBoat, boolean fishing, long lastAttackMs, float fallDistance,
                          float hurtPan, boolean cues) {
    }

    /**
     * One effect to play. {@code pan} is -1 left to 1 right; {@code panTo} is where it ends for
     * effects that move across the grips (NaN otherwise). {@code gain} is linear, from distance.
     * {@code runtime} holds the effect's runtime inputs (fall height and so on).
     */
    public record Play(String effect, String event, float pan, float panTo, float gain, float pitch,
                       long delayMs, java.util.Map<String, Double> runtime) {
    }

    static final Set<String> HOSTILE = Set.of("zombie_villager", "illusioner", "elder_guardian", "zombie", "skeleton",
            "spider", "enderman", "witch", "husk", "drowned", "stray", "bogged", "pillager", "vindicator", "evoker",
            "ravager", "piglin_brute", "piglin", "zombified_piglin", "hoglin", "zoglin", "blaze", "ghast", "phantom",
            "wither_skeleton", "silverfish", "endermite", "guardian", "shulker", "vex", "warden", "creaking");
    static final Set<String> STEPPERS = Set.of("zombie", "skeleton", "spider", "husk", "drowned", "stray", "bogged",
            "ravager", "piglin_brute", "piglin", "hoglin", "zoglin", "wither_skeleton", "silverfish", "endermite",
            "warden", "creaking");
    static final Set<String> BOSSES = Set.of("entity.ender_dragon.growl", "entity.ender_dragon.flap",
            "entity.ender_dragon.death", "entity.wither.spawn", "entity.wither.ambient", "entity.wither.death",
            "entity.warden.emerge", "entity.elder_guardian.curse", "event.raid.horn");
    static final Set<String> CONTAINERS = Set.of("block.chest.open", "block.chest.close", "block.ender_chest.open",
            "block.ender_chest.close", "block.barrel.open", "block.barrel.close", "block.shulker_box.open",
            "block.shulker_box.close", "block.copper_chest.open", "block.vault.open_shutter");

    private long lastXpMs = -1;
    private long lastShotMs = -1;
    private int xpRun;

    /** The effects this sound starts: none, one, or an effect and a cue. */
    public List<Play> route(Sound s, Context c) {
        List<Play> out = new ArrayList<>(1);
        String id = s.id();
        double d = s.distance();
        boolean own = !s.placed() || d <= OWN;
        String[] part = id.split("\\.");

        switch (id) {
            case "entity.player.hurt", "entity.player.hurt_on_fire", "entity.player.hurt_freeze",
                 "entity.player.hurt_drown" -> {
                if (own) out.add(play("hurt", s, c.hurtPan(), 1));
            }
            case "entity.player.attack.crit" -> {
                if (own) add(out, "crit", s, c, 1);
            }
            case "entity.player.attack.sweep" -> {
                if (own) out.add(new Play("sweep", id, -1, 1, 1, s.pitch(), 0, java.util.Map.of()));
            }
            case "entity.player.attack.strong", "entity.player.attack.knockback" -> {
                if (own) add(out, "strong_hit", s, c, 1);
            }
            case "item.shield.block" -> {
                if (own) add(out, "shield_block", s, c, 1);
            }
            case "item.shield.break" -> {
                if (own) out.add(play("shield_break", s, 0, 1));
            }
            case "entity.arrow.hit", "entity.arrow.hit_player" -> {
                // Yours if you fired in the last few seconds.
                if (lastShotMs >= 0 && s.nowMs() - lastShotMs < 8_000 && d <= 64) add(out, "arrow_hit", s, c, 1);
            }
            case "entity.arrow.shoot", "item.crossbow.shoot", "item.trident.throw" -> {
                if (own) {
                    out.add(play("shoot", s, 0, 1));
                    lastShotMs = s.nowMs();
                } else if (c.cues() && id.equals("entity.arrow.shoot") && d <= 32) add(out, "cue_arrow", s, c, falloff(d, 32));
            }
            case "entity.player.small_fall", "entity.player.big_fall" -> {
                if (own) out.add(play("fall_damage", s, 0, 1, "height", Math.max(4, c.fallDistance())));
            }
            case "entity.generic.explode" -> add(out, "explosion", s, c, falloff(d, EXPLOSION_RANGE));
            case "entity.lightning_bolt.thunder" -> {
                double far = Math.min(1, d / THUNDER_FAR);
                out.add(new Play("thunder", id, 0, Float.NaN, 1, s.pitch(), Math.round(far * 2500),
                        java.util.Map.of("distance", far)));
            }
            case "weather.rain", "weather.rain.above" -> out.add(play("rain", s, 0, 1));
            case "block.lava.ambient" -> add(out, "lava", s, c, falloff(d, 16));
            case "block.lava.pop" -> {
                if (c.cues()) add(out, "cue_lava", s, c, falloff(d, 16));
            }
            case "block.portal.ambient" -> add(out, "portal", s, c, falloff(d, 16));
            case "item.elytra.flying" -> {
                if (c.gliding()) out.add(play("elytra", s, 0, 1));
            }
            case "entity.minecart.riding" -> {
                if (c.inMinecart()) out.add(play("minecart", s, 0, 1));
            }
            case "entity.horse.gallop", "entity.horse.step" -> {
                if (c.onHorse() && d <= 3) out.add(play("horse", s, 0, 1));
            }
            case "entity.firework_rocket.launch" -> {
                if (c.gliding() && own) out.add(play("firework", s, 0, 1));
            }
            case "entity.boat.paddle_water", "entity.boat.paddle_land" -> {
                if (c.inBoat() && d <= 3) out.add(play("boat", s, 0, 1));
            }
            case "item.trident.riptide_1", "item.trident.riptide_2", "item.trident.riptide_3" -> {
                if (own) out.add(play("riptide", s, 0, 1));
            }
            case "ui.hud.bubble_pop" -> out.add(play("air_low", s, 0, 1));
            case "entity.generic.eat" -> {
                if (own) out.add(play("eating", s, 0, 1));
            }
            case "entity.generic.drink" -> {
                if (own) out.add(play("drinking", s, 0, 1));
            }
            case "item.totem.use" -> {
                if (own) out.add(play("totem", s, 0, 1));
            }
            case "entity.player.death" -> {
                if (own) out.add(play("death", s, 0, 1));
            }
            case "entity.player.teleport", "item.chorus_fruit.teleport" -> {
                if (own) out.add(play("teleport", s, 0, 1));
            }
            case "block.anvil.use", "block.anvil.land", "block.anvil.place" -> add(out, "anvil", s, c, falloff(d, 16));
            case "block.bell.use" -> add(out, "bell", s, c, falloff(d, 32));
            case "entity.player.splash", "entity.player.splash.high_speed" -> {
                if (own) out.add(play("splash", s, 0, 1));
            }
            case "entity.experience_orb.pickup" -> {
                xpRun = lastXpMs >= 0 && s.nowMs() - lastXpMs < XP_RUN_MS ? Math.min(12, xpRun + 1) : 0;
                lastXpMs = s.nowMs();
                out.add(play("xp", s, 0, 1, "pickup", xpRun));
            }
            case "entity.player.levelup" -> out.add(play("level_up", s, 0, 1));
            case "entity.item.pickup" -> {
                if (own) out.add(play("item_pickup", s, 0, 1));
            }
            case "entity.fishing_bobber.splash", "entity.fishing_bobber.throw", "entity.fishing_bobber.retrieve" -> {
                if (c.fishing() || own) out.add(play("fishing", s, 0, 1));
            }
            case "entity.creeper.primed", "entity.tnt.primed" -> {
                // Always at full strength: there's no ignoring this one.
                if (c.cues() && d <= 24) add(out, "cue_danger", s, c, 1);
            }
            case "entity.warden.heartbeat", "entity.warden.sonic_boom" -> {
                if (c.cues() && d <= 32) add(out, "cue_warden", s, c, falloff(d, 32));
            }
            default -> routeFamily(out, s, c, part, d, own);
        }
        if (BOSSES.contains(id)) add(out, "boss", s, c, 1);
        if (CONTAINERS.contains(id) && d <= REACH) add(out, "container", s, c, 1);
        return out;
    }

    /** Sounds named by family: block.&lt;group&gt;.break, entity.&lt;mob&gt;.ambient, doors and so on. */
    private void routeFamily(List<Play> out, Sound s, Context c, String[] part, double d, boolean own) {
        if (part.length != 3) return;
        String kind = part[0], what = part[1], action = part[2];
        if (kind.equals("block") && what.equals("note_block")) {
            // The game's pitch carries the note: 2^((note-12)/12).
            double note = Math.round(12 + 12 * Math.log(Math.max(0.05, s.pitch())) / Math.log(2));
            if (d <= 48) out.add(new Play("note_block", s.id(), placedPan(s, c), Float.NaN, (float) falloff(d, 48),
                    s.pitch(), 0, java.util.Map.of("note", note)));
            return;
        }
        if (kind.equals("block")) {
            boolean door = what.endsWith("_door") || what.endsWith("_trapdoor") || what.endsWith("_fence_gate")
                    || what.equals("fence_gate");
            if (door && (action.equals("open") || action.equals("close"))) {
                if (d <= 3.5) add(out, "door", s, c, 1);
                else if (c.cues() && d <= 16) add(out, "cue_door", s, c, falloff(d, 16));
                return;
            }
            switch (action) {
                case "break" -> {
                    if (d <= REACH) add(out, "break_block", s, c, 1);
                }
                case "hit" -> {
                    if (c.mining() && d <= REACH) add(out, "mining_crack", s, c, 1);
                }
                case "place" -> {
                    if (d <= REACH) add(out, "place_block", s, c, 1);
                }
                case "step" -> {
                    if (ownStep(s)) out.add(play("footsteps", s, 0, 1));
                }
                default -> {
                }
            }
        } else if (kind.equals("entity")) {
            if (action.equals("step") && STEPPERS.contains(what)) {
                if (c.cues() && !ownStep(s) && d <= STEP_RANGE) add(out, "cue_footsteps", s, c, falloff(d, STEP_RANGE));
            } else if (action.equals("ambient")) {
                if (HOSTILE.contains(what)) {
                    if (c.cues() && d <= 16) add(out, "cue_hostile", s, c, falloff(d, 16));
                } else if (d <= 16) {
                    add(out, "animals", s, c, falloff(d, 16));
                }
            } else if (action.equals("hurt") && !what.equals("player")) {
                if (s.nowMs() - c.lastAttackMs() < 600 && d <= REACH + 1) add(out, "mob_hurt", s, c, 1);
            } else if (action.equals("death") && !what.equals("player")) {
                if (d <= 16) add(out, "mob_death", s, c, falloff(d, 16));
            }
        }
    }

    /** A placed effect, panned to the sound's side. */
    private static void add(List<Play> out, String effect, Sound s, Context c, double gain) {
        float pan = s.placed() && s.distance() > 0.75 ? pan(s.dx(), s.dz(), c.yawDeg()) : 0;
        out.add(new Play(effect, s.id(), pan, Float.NaN, (float) gain, s.pitch(), 0, java.util.Map.of()));
    }

    /** Your own steps play at your feet, just under your eyes. */
    static boolean ownStep(Sound s) {
        return !s.placed() || (Math.hypot(s.dx(), s.dz()) <= 1 && s.dy() >= -2.2 && s.dy() <= 0.5);
    }

    private static float placedPan(Sound s, Context c) {
        return s.placed() && s.distance() > 0.75 ? pan(s.dx(), s.dz(), c.yawDeg()) : 0;
    }

    private static Play play(String effect, Sound s, float pan, double gain) {
        return new Play(effect, s.id(), pan, Float.NaN, (float) gain, s.pitch(), 0, java.util.Map.of());
    }

    private static Play play(String effect, Sound s, float pan, double gain, String key, double value) {
        return new Play(effect, s.id(), pan, Float.NaN, (float) gain, s.pitch(), 0, java.util.Map.of(key, value));
    }

    /** Linear fade with distance, as the game fades sounds, but never below a feelable floor. */
    static double falloff(double d, double range) {
        return Math.max(0.15, 1 - d / range);
    }

    /**
     * How far right (1) or left (-1) a point is, seen by a player facing {@code yawDeg}.
     * Minecraft's yaw 0 faces +Z, and the player's right hand then points to -X.
     */
    public static float pan(double dx, double dz, float yawDeg) {
        double yaw = Math.toRadians(yawDeg);
        double rightX = -Math.cos(yaw), rightZ = -Math.sin(yaw);
        double len = Math.hypot(dx, dz);
        if (len < 1e-6) return 0;
        return (float) ((dx * rightX + dz * rightZ) / len);
    }
}

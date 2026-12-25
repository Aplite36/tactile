package io.github.aplite36.tactile.core.haptics.grip;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GripRouterTest {
    private static final double NONE = Double.NaN;

    private static GripRouter.Context ctx(boolean cues) {
        return new GripRouter.Context(0, false, false, false, false, false, false, -1, 0, 0, cues);
    }

    private static GripRouter.Sound at(String id, double dx, double dz, long now) {
        return new GripRouter.Sound(id, dx, 0, dz, 1, 1, now);
    }

    private static List<String> effects(List<GripRouter.Play> plays) {
        return plays.stream().map(GripRouter.Play::effect).toList();
    }

    @Test
    void blockFamiliesFollowTheBlockAndDistance() {
        GripRouter r = new GripRouter();
        assertEquals(List.of("break_block"), effects(r.route(at("block.deepslate.break", 2, 0, 0), ctx(false))));
        assertEquals(List.of(), effects(r.route(at("block.deepslate.break", 20, 0, 0), ctx(false))));
        assertEquals(List.of("place_block"), effects(r.route(at("block.wool.place", 1, 1, 0), ctx(false))));
        assertEquals(List.of("footsteps"), effects(r.route(at("block.grass.step", 0, 0.2, 0), ctx(false))));
        assertEquals(List.of("footsteps"), effects(r.route(new GripRouter.Sound("block.stone.step", 0.1, -1.62, 0, 1, 1, 0), ctx(true))));
        // Hits only count while you're digging.
        assertEquals(List.of(), effects(r.route(at("block.stone.hit", 1, 0, 0), ctx(false))));
    }

    @Test
    void noteBlocksPlayTheirNote() {
        GripRouter r = new GripRouter();
        var plays = r.route(new GripRouter.Sound("block.note_block.bell", 3, 0, 0, 1, 2, 0), ctx(false));
        assertEquals(List.of("note_block"), effects(plays));
        assertEquals(24.0, plays.get(0).runtime().get("note"), 1e-9);
        assertEquals(List.of(), effects(r.route(at("block.note_block.harp", 60, 0, 0), ctx(false))));
    }

    @Test
    void doorsAreYoursUpCloseAndCuesFurtherAway() {
        GripRouter r = new GripRouter();
        assertEquals(List.of("door"), effects(r.route(at("block.iron_trapdoor.open", 1, 1, 0), ctx(true))));
        assertEquals(List.of("cue_door"), effects(r.route(at("block.fence_gate.close", 8, 0, 0), ctx(true))));
        assertEquals(List.of(), effects(r.route(at("block.fence_gate.close", 8, 0, 0), ctx(false))));
    }

    @Test
    void mobsAreCuesOrAnimals() {
        GripRouter r = new GripRouter();
        assertEquals(List.of("cue_hostile"), effects(r.route(at("entity.zombie.ambient", 5, 0, 0), ctx(true))));
        assertEquals(List.of(), effects(r.route(at("entity.zombie.ambient", 5, 0, 0), ctx(false))));
        assertEquals(List.of("animals"), effects(r.route(at("entity.cow.ambient", 5, 0, 0), ctx(false))));
        assertEquals(List.of("cue_footsteps"), effects(r.route(at("entity.spider.step", 6, 0, 0), ctx(true))));
    }

    @Test
    void cuesPanToTheirSide() {
        GripRouter r = new GripRouter();
        // Facing +Z (yaw 0), the right hand points to -X.
        GripRouter.Play p = r.route(at("entity.skeleton.ambient", -5, 0, 0), ctx(true)).get(0);
        assertTrue(p.pan() > 0.9, "right side: " + p.pan());
        assertTrue(p.gain() < 1 && p.gain() > 0.5, "nearer is stronger: " + p.gain());
    }

    @Test
    void xpPickupsInARowClimb() {
        GripRouter r = new GripRouter();
        double first = r.route(at("entity.experience_orb.pickup", 0, 0, 0), ctx(false)).get(0).runtime().get("pickup");
        double second = r.route(at("entity.experience_orb.pickup", 0, 0, 500), ctx(false)).get(0).runtime().get("pickup");
        double later = r.route(at("entity.experience_orb.pickup", 0, 0, 5000), ctx(false)).get(0).runtime().get("pickup");
        assertEquals(0, first);
        assertEquals(1, second);
        assertEquals(0, later);
    }

    @Test
    void thunderWaitsForItsDistance() {
        GripRouter r = new GripRouter();
        GripRouter.Play p = r.route(at("entity.lightning_bolt.thunder", 80, 0, 0), ctx(false)).get(0);
        assertEquals(0.5, p.runtime().get("distance"), 1e-9);
        assertEquals(1250, p.delayMs());
    }

    @Test
    void arrowHitsAreYoursOnlyAfterYouFire() {
        GripRouter r = new GripRouter();
        assertEquals(List.of(), effects(r.route(at("entity.arrow.hit", 10, 0, 0), ctx(false))));
        assertEquals(List.of("shoot"), effects(r.route(new GripRouter.Sound("entity.arrow.shoot", NONE, NONE, NONE, 1, 1, 100), ctx(false))));
        assertEquals(List.of("arrow_hit"), effects(r.route(at("entity.arrow.hit", 10, 0, 900), ctx(false))));
    }

    @Test
    void someoneElsesArrowIsACue() {
        GripRouter r = new GripRouter();
        assertEquals(List.of("cue_arrow"), effects(r.route(at("entity.arrow.shoot", 10, 0, 0), ctx(true))));
    }

    @Test
    void containersAndBosses() {
        GripRouter r = new GripRouter();
        assertEquals(List.of("container"), effects(r.route(at("block.barrel.open", 2, 0, 0), ctx(false))));
        assertEquals(List.of("boss"), effects(r.route(at("event.raid.horn", 40, 0, 0), ctx(false))));
    }

    @Test
    void inputsChangeVolumeAndPitch() {
        var bow = GripInputs.apply("bow_draw", java.util.Map.of("draw", 1.0), java.util.Map.of(), java.util.Map.of(), 1);
        assertEquals(1.0, bow.volume(), 1e-9);
        assertEquals(Math.pow(2, 4 / 12.0), bow.pitch(), 1e-9);
        var thunder = GripInputs.apply("thunder", java.util.Map.of("distance", 1.0), java.util.Map.of(), java.util.Map.of(), 1);
        assertEquals(1.0, thunder.over().get("muffle"));
        assertEquals(0.4, thunder.volume(), 1e-9);
        var note = GripInputs.apply("note_block", java.util.Map.of(), java.util.Map.of(), java.util.Map.of("tone", 200), 4);
        assertEquals(400.0, (double) note.over().get("tone"), 1e-9);
        assertEquals(70, GripInputs.heartbeatBpm(8), 1e-9);
        assertEquals(120, GripInputs.heartbeatBpm(1), 1e-9);
    }

    @Test
    void thunderFromNearlyTheSamePlaceIsConvertedOnce() {
        var a = GripInputs.apply("thunder", java.util.Map.of("distance", 0.512), java.util.Map.of(), java.util.Map.of(), 1);
        var b = GripInputs.apply("thunder", java.util.Map.of("distance", 0.531), java.util.Map.of(), java.util.Map.of(), 1);
        assertEquals(a, b);
    }
}

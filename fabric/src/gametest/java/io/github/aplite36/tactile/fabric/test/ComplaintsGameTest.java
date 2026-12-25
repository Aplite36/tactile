package io.github.aplite36.tactile.fabric.test;

import io.github.aplite36.tactile.fabric.TactileClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.phys.Vec3;

import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.FULL;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.IDLE;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.check;
import static io.github.aplite36.tactile.fabric.test.ControlsGameTest.state;

/** Things players of controller mods often report, tried in a real world. */
public final class ComplaintsGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            var server = world.getServer();
            server.runCommand("gamemode creative @a");
            server.runCommand("tp @a 0 200 0 0 0");
            server.runCommand("fill -12 197 -12 12 197 40 minecraft:stone");
            server.runCommand("fill -12 198 -12 12 199 40 minecraft:stone");
            server.runCommand("fill -11 199 -11 11 199 39 minecraft:water");
            ctx.waitTicks(20);
            boat(ctx, server);
        } finally {
            TactileClient.simulate(null);
        }
    }

    /** A thumb never pushes exactly straight, and a boat turns for as long as "left" or "right" is held. */
    private static void boat(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
        server.runCommand("summon minecraft:oak_boat 0 200 0 {Rotation:[0f,0f]}");
        ctx.waitTicks(10);
        server.runCommand("ride @p mount @e[type=minecraft:oak_boat,limit=1]");
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.player.getVehicle() != null), "sitting in a boat");

        float yaw = boatYaw(ctx);
        Vec3 from = ctx.computeOnClient(mc -> mc.player.position());
        hold(ctx, FULL / 12, FULL, 40);
        float turned = Math.abs(boatYaw(ctx) - yaw);
        double moved = ctx.computeOnClient(mc -> mc.player.position()).distanceTo(from);
        check(turned < 2, "pushing almost straight ahead keeps the boat straight (turned " + turned + " degrees)");
        check(moved > 3, "the left stick rows a boat (" + moved + " blocks)");

        yaw = boatYaw(ctx);
        hold(ctx, FULL * 7 / 10, FULL * 7 / 10, 20);
        check(boatYaw(ctx) - yaw > 5, "pushing diagonally turns it (" + (boatYaw(ctx) - yaw) + " degrees)");
    }

    private static float boatYaw(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> mc.player.getVehicle().getYRot());
    }

    private static void hold(ClientGameTestContext ctx, int x, int y, int ticks) {
        TactileClient.simulate(state(0, x, y, 0, 0, 0, 0));
        ctx.waitTicks(ticks);
        TactileClient.simulate(IDLE);
        ctx.waitTicks(20);
    }
}

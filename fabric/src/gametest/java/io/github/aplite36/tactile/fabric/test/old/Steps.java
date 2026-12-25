//? if <1.21.9 {
/*package io.github.aplite36.tactile.fabric.test.old;

import net.minecraft.client.Minecraft;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/^*
 * Makes the game and the test take turns: the game stops before each tick until the test waits for the
 * next one, and the server ticks no faster than the client.
 ^/
public final class Steps {
    interface Work {
        void run() throws Throwable;
    }

    private static final Semaphore GAME = new Semaphore(0), TEST = new Semaphore(0), SERVER = new Semaphore(0);
    private static volatile Work work;
    private static volatile Throwable failure;
    private static volatile boolean testing, paceServer;
    private static boolean working;

    private Steps() {
    }

    static void begin(Runnable tests) {
        testing = true;
        Thread t = new Thread(tests, "Test thread");
        t.setDaemon(true);
        t.start();
    }

    static void end() {
        testing = false;
        paceServer(false);
        GAME.release();
    }

    /^* The game's side, before each tick. ^/
    public static void beforeTick() {
        // Loading and leaving a world tick the game from inside the test's own work.
        if (!testing || working) return;
        TEST.release();
        while (true) {
            GAME.acquireUninterruptibly();
            Work w = work;
            if (w == null) break;
            work = null;
            working = true;
            try {
                w.run();
            } catch (Throwable e) {
                failure = e;
            } finally {
                working = false;
                TEST.release();
            }
        }
        if (paceServer) SERVER.release();
    }

    /^* The test's side: waits until the game is about to tick. ^/
    static void awaitGame() {
        TEST.acquireUninterruptibly();
    }

    static void tick() {
        GAME.release();
        TEST.acquireUninterruptibly();
    }

    @SuppressWarnings("unchecked")
    static <E extends Throwable> void onClient(Work w) throws E {
        work = w;
        GAME.release();
        TEST.acquireUninterruptibly();
        Throwable e = failure;
        failure = null;
        if (e != null) throw (E) e;
    }

    static void paceServer(boolean on) {
        SERVER.drainPermits();
        paceServer = on;
    }

    /^* The server's side: whether it may tick. Never waits for long, in case the client is waiting for it. ^/
    public static boolean serverMayTick() {
        if (!paceServer || Minecraft.getInstance().isPaused()) return true;
        try {
            return SERVER.tryAcquire(1, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            return true;
        }
    }
}
*///?}

package dev.pitufos.client.modules.DrDonut;

import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;

/**
 * Steps with waits in between, written from top to bottom. The body has a thread of its own, but it only ever runs while
 * the game thread stands still in {@link #tick}, so it may read the game like any module. What must run on the game
 * thread itself (screens, the mouse) goes through {@link #game}.
 */
final class Script {
    /** Thrown inside the body once the script was stopped. */
    static final class Stopped extends RuntimeException {
        Stopped() { super(null, null, false, false); }
    }

    private final Semaphore turn = new Semaphore(0), done = new Semaphore(0);
    private Runnable job;
    private volatile boolean stopped;
    private boolean finished;
    private RuntimeException failure;

    Script(String name, Runnable body) {
        Thread thread = new Thread(() -> {
            try {
                pause();
                body.run();
            } catch (Stopped ignored) {
            } catch (RuntimeException e) {
                failure = e;
            } catch (LinkageError e) {
                failure = new IllegalStateException(e);
            } finally {
                finished = true;
                done.release();
            }
        }, name);
        thread.setDaemon(true);
        thread.start();
    }

    /** Runs the body up to its next wait. False once it has ended; an error in the body comes out here. */
    boolean tick() {
        while (!stopped && !finished) {
            turn.release();
            done.acquireUninterruptibly();
            if (finished || job == null) break;
            Runnable now = job;
            job = null;
            try {
                now.run();
            } catch (RuntimeException e) {
                stop();
                throw e;
            }
        }
        if (failure != null) {
            RuntimeException e = failure;
            failure = null;
            throw e;
        }
        return !stopped && !finished;
    }

    /** From any thread. The body ends at its current wait and touches nothing more. */
    void stop() {
        stopped = true;
        turn.release();
    }

    private void pause() {
        turn.acquireUninterruptibly();
        if (stopped) throw new Stopped();
    }

    private void next() {
        done.release();
        pause();
    }

    // The rest is for the body.

    void game(Runnable action) {
        job = action;
        next();
    }

    void ticks(int count) { for (int i = 0; i < count; i++) next(); }

    void sleep(long ms) { ticks((int) ((ms + 49) / 50)); }

    /** Waits until {@code condition} holds. False after {@code ms} without it. */
    boolean until(BooleanSupplier condition, long ms) {
        for (long left = (ms + 49) / 50; !condition.getAsBoolean(); left--) {
            if (left <= 0) return false;
            next();
        }
        return true;
    }
}

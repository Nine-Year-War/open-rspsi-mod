package rspsi.library;

import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

/**
 * Work that must run on the game client's thread, between frames: reading item, NPC and object
 * definitions (the client reuses a few shared objects and one read buffer for them, which its own
 * drawing also uses) and drawing with its 2D and 3D renderers (whose state is shared).
 *
 * <p>The game loop calls {@link #runPending} after each frame. Without a game loop (tests), work
 * runs at once on the caller's thread if {@link #direct} is set.
 */
public final class GameThread {

    /** A task, and how many more frames it may wait for what it needs (a model still loading). */
    private record Task(Supplier<Boolean> step) {
    }

    private static final Queue<Task> tasks = new ConcurrentLinkedQueue<>();

    /** Runs work at once, on the calling thread (when there is no game loop). */
    public static volatile boolean direct;

    private GameThread() {
    }

    /** Runs work on the game thread; the future completes there. */
    public static <T> CompletableFuture<T> submit(Callable<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        Supplier<Boolean> step = () -> {
            try {
                future.complete(work.call());
            } catch (Exception | Error e) {
                future.completeExceptionally(e);
            }
            return true;
        };
        if (direct) {
            step.get();
        } else {
            tasks.add(new Task(step));
        }
        return future;
    }

    /**
     * Runs work on the game thread that may not be able to finish yet (it returns null, as when a
     * model is still being read from the cache): it is tried again each frame, up to
     * {@code frames} times, after which the future completes with null.
     */
    public static <T> CompletableFuture<T> submitRetrying(Supplier<T> attempt, int frames) {
        CompletableFuture<T> future = new CompletableFuture<>();
        int[] left = {frames};
        Supplier<Boolean> step = () -> {
            try {
                T result = attempt.get();
                if ((result != null) || (--left[0] <= 0)) {
                    future.complete(result);
                    return true;
                }
                return false;
            } catch (Exception | Error e) {
                future.completeExceptionally(e);
                return true;
            }
        };
        if (direct) {
            while (!step.get()) {
                Thread.onSpinWait();
            }
        } else {
            tasks.add(new Task(step));
        }
        return future;
    }

    /**
     * Runs waiting work, for up to about {@code budgetMillis}; work that is not ready yet waits for
     * the next frame. Called by the game loop.
     */
    public static void runPending(long budgetMillis) {
        long end = System.nanoTime() + (budgetMillis * 1_000_000L);
        int count = tasks.size();
        for (int i = 0; (i < count) && (System.nanoTime() < end); i++) {
            Task task = tasks.poll();
            if (task == null) {
                return;
            }
            if (!task.step().get()) {
                tasks.add(task); // not ready: next frame
            }
        }
    }

}

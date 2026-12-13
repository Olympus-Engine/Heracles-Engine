package fr.olympus.heracles.concurrent;

import fr.olympus.heracles.HeraclesContext;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Synchronized FIFO handoff. No command, completion or error handler runs under the queue lock. */
public final class CommandQueue {
    private record Request<T>(WorldCommand<T> command, CompletableFuture<T> result) {
        void run(HeraclesContext world, Consumer<Throwable> errors) {
            try {
                T value = command.execute(world);
                if (result != null) result.complete(value);
            } catch (RuntimeException failure) {
                if (result != null) result.completeExceptionally(failure);
                else errors.accept(failure);
            }
        }
    }

    private final ArrayDeque<Request<?>> queue = new ArrayDeque<>();
    private boolean closed;

    public synchronized <T> void offer(WorldCommand<T> command, CompletableFuture<T> result) {
        if (closed) throw new RejectedExecutionException("World closed");
        queue.addLast(new Request<>(Objects.requireNonNull(command), result));
    }

    private synchronized int pending() { return queue.size(); }
    private synchronized Request<?> poll() { return queue.pollFirst(); }

    public void drain(HeraclesContext world, Consumer<Throwable> errors) {
        for (int n = pending(); n > 0; n--) {
            var request = poll();
            if (request == null) break;
            request.run(world, errors);
        }
    }

    public void close() {
        synchronized (this) { closed = true; }
        for (Request<?> request; (request = poll()) != null;) {
            if (request.result != null)
                request.result.completeExceptionally(new RejectedExecutionException("World closed"));
        }
    }
}

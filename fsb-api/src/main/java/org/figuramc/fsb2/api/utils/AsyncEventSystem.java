package org.figuramc.fsb2.api.utils;


import com.google.common.collect.ListMultimap;
import com.google.common.collect.Multimaps;
import org.figuramc.fsb2.api.utils.ImmediateEventSystem.Event;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class AsyncEventSystem {
    @FunctionalInterface
    public interface AsyncFSBEventHandler<T extends Event, C> {
        @NotNull CompletableFuture<Void> act(T event, C context);
    }

    @FunctionalInterface
    public interface AsyncFSBReturnableEventHandler<T extends Event, C, R> {
        @NotNull CompletableFuture<R> act(T event, C context, R previousValue);
    }

    public static class AsyncEventBus<T extends Event, C> {
        private final ListMultimap<Integer, AsyncFSBEventHandler<T, C>> handlers = Multimaps.newListMultimap(
                new TreeMap<>(Collections.reverseOrder()), ArrayList::new
        );
        private final ReadWriteLock lock = new ReentrantReadWriteLock();

        /**
         * Register an event handler. <b>Higher priority runs first.</b> Builtins are priority 0.
         */
        public void register(AsyncFSBEventHandler<T, C> handler, int priority) {
            try (Locking.Resource ignored = Locking.use(lock.writeLock())) {
                handlers.put(priority, handler);
            }
        }

        public CompletableFuture<Void> dispatch(T event, C context) {
            CompletableFuture<Void> token = CompletableFuture.completedFuture(null);

            try (Locking.Resource ignored = Locking.use(lock.readLock())) {
                for (Collection<AsyncFSBEventHandler<T, C>> handlers : handlers.asMap().values()) {
                    for (AsyncFSBEventHandler<T, C> handler : handlers) {
                        token = token.thenCompose(whatever -> {
                            if (event.stopped()) return CompletableFuture.completedFuture(null);
                            return handler.act(event, context);
                        });
                    }
                }
            }

            return token;
        }
    }

    public static class AsyncReturnableEventBus<T extends Event, C, R> {
        private final ListMultimap<Integer, AsyncFSBReturnableEventHandler<T, C, R>> handlers = Multimaps.newListMultimap(
                new TreeMap<>(Collections.reverseOrder()), ArrayList::new
        );
        private final ReadWriteLock lock = new ReentrantReadWriteLock();

        /**
         * Register an event handler. <b>Higher priority runs first.</b> Builtins are priority 0.
         */
        public void register(AsyncFSBReturnableEventHandler<T, C, R> handler, int priority) {
            try (Locking.Resource ignored = Locking.use(lock.writeLock())) {
                handlers.put(priority, handler);
            }
        }

        public CompletableFuture<@Nullable R> dispatch(T event, C context) {
            CompletableFuture<R> token = CompletableFuture.completedFuture(null);

            try (Locking.Resource ignored = Locking.use(lock.readLock())) {
                for (Collection<AsyncFSBReturnableEventHandler<T, C, R>> handlers : handlers.asMap().values()) {
                    for (AsyncFSBReturnableEventHandler<T, C, R> handler : handlers) {
                        token = token.thenCompose(previous -> {
                            if (event.stopped()) return CompletableFuture.completedFuture(null);
                            return handler.act(event, context, previous);
                        });
                    }
                }
            }

            return token;
        }
    }
}


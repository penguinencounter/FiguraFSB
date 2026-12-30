package org.figuramc.fsb2.api.utils;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

public class Scheduler {
    @FunctionalInterface
    public interface Ticker {

        /**
         * Perform the action.
         *
         * @return {@code true}, to keep this ticker in the schedule, or {@code false} to dequeue it.
         */
        boolean act();
    }

    private final ConcurrentLinkedQueue<Ticker> targets = new ConcurrentLinkedQueue<>();

    public Scheduler() {

    }

    public void tick() {
        targets.removeIf(next -> !next.act());
    }

    public void enqueue(Ticker t) {
        targets.add(t);
    }

    public void once(Runnable action) {
        enqueue(makeOnce(action));
    }

    public void forever(Runnable action) {
        enqueue(makeForever(action));
    }

    public void countDown(Runnable action, int numTicks) {
        enqueue(new Alarm(action, numTicks));
    }

    public static Ticker makeOnce(Runnable action) {
        return () -> {
            action.run();
            return false;
        };
    }

    public static Ticker makeForever(Runnable action) {
        return () -> {
            action.run();
            return true;
        };
    }

    /**
     * Run an action after a specified number of ticks.
     */
    public static class Alarm implements Ticker {
        protected final Runnable action;
        protected int ticks;

        /**
         * Run an action after a specified number of ticks.
         */
        public Alarm(Runnable action, int ticks) {
            this.action = action;
            this.ticks = ticks;
        }

        @Override
        public boolean act() {
            if (--ticks <= 0) {
                action.run();
                return false;
            } else return true;
        }
    }

    public static class Interval implements Ticker {
        protected final Supplier<Boolean> action;
        protected int ticks;
        protected final int durationBetween;

        /**
         * Run an action after a specified number of ticks.
         */
        public Interval(Supplier<Boolean> action, int ticks) {
            this.action = action;
            this.ticks = ticks;
            this.durationBetween = ticks;
        }

        public Interval(Runnable action, int ticks) {
            this(
                    () -> {
                        action.run();
                        return true;
                    }, ticks
            );
        }

        @Override
        public boolean act() {
            if (--ticks <= 0) {
                ticks = durationBetween;
                return action.get();
            }
            return true;
        }
    }

    /**
     * Run an action after at least the specified duration in seconds.
     */
    public static class RealTimeAlarm implements Ticker {
        protected final Runnable action;
        protected long scheduledCompletion;

        /**
         * Run an action after at least the specified duration in seconds.
         */
        public RealTimeAlarm(Runnable action, double seconds) {
            this.action = action;
            scheduledCompletion = System.nanoTime() + (long) (seconds * 1e9);
        }

        @Override
        public boolean act() {
            if (System.nanoTime() > scheduledCompletion) {
                action.run();
                return false;
            } else return true;
        }
    }

    public static class RealTimeInterval implements Ticker {
        protected final Supplier<Boolean> action;
        protected long scheduledCompletion;
        protected final double durationBetween;

        /**
         * Run an action after a specified number of ticks.
         */
        public RealTimeInterval(Supplier<Boolean> action, double seconds) {
            this.action = action;
            scheduledCompletion = System.nanoTime() + (long) (seconds * 1e9);
            this.durationBetween = seconds;
        }

        public RealTimeInterval(Runnable action, double seconds) {
            this(
                    () -> {
                        action.run();
                        return true;
                    }, seconds
            );
        }

        @Override
        public boolean act() {
            if (System.nanoTime() > scheduledCompletion) {
                boolean result = action.get();
                scheduledCompletion = System.nanoTime() + (long) (durationBetween * 1e9);
                return result;
            }
            return true;
        }
    }

    /**
     * Run an action after at least the specified duration in seconds.
     */
    public static class Watchdog extends RealTimeAlarm {
        protected boolean cancelled = false;

        /**
         * Run an action after at least the specified duration in seconds.
         */
        public Watchdog(Runnable onTimeout, double initialDuration) {
            super(onTimeout, initialDuration);
        }

        public void kick(double newDuration) {
            long newCompletion = System.nanoTime() + (long) (newDuration * 1e9);
            scheduledCompletion = Math.max(scheduledCompletion, newCompletion);
        }

        public void cancel() {
            cancelled = true;
        }

        @Override
        public boolean act() {
            if (cancelled) return false;
            if (System.nanoTime() > scheduledCompletion) {
                action.run();
                return false;
            }
            return true;
        }
    }
}

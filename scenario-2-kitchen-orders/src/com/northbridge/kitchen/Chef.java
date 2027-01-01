package com.northbridge.kitchen;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

public class Chef implements Runnable {

    private final String chefName;
    private final Station station;

    private final BlockingQueue<Order> stationQueue;
    private final KitchenStats kitchenStats;
    private final CountDownLatch readySignal;
    private final CountDownLatch startGate;

    private final boolean displayActivity;
    // Controls normal shift termination
    private volatile boolean onShift = true;
    // Controls final kitchen shutdown
    private volatile boolean drainQueueOnExit = false;

    public Chef(
            String chefName,
            Station station,
            BlockingQueue<Order> stationQueue,
            KitchenStats kitchenStats,
            CountDownLatch readySignal,
            CountDownLatch startGate,
            boolean displayActivity
    ) {
        this.chefName = Objects.requireNonNull(chefName);
        this.station = Objects.requireNonNull(station);
        this.stationQueue = Objects.requireNonNull(stationQueue);
        this.kitchenStats = Objects.requireNonNull(kitchenStats);
        this.readySignal = Objects.requireNonNull(readySignal);
        this.startGate = Objects.requireNonNull(startGate);
        this.displayActivity = displayActivity;
    }

    // Stop accepting further orders after the current order
    public void requestShiftEnd() {
        onShift = false;
    }

    // Stop after processing every remaining order
    public void requestFinalDrain() {
        drainQueueOnExit = true;
        onShift = false;
    }

    @Override
    public void run() {

        boolean interrupted = false;
        // Tell ShiftManager that this chef has started
        readySignal.countDown();

        // Wait until ShiftManager releases the team
        while (true) {
            try {
                startGate.await();
                break;
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }

        log("started for station " + station);

        try {
            while (onShift || (drainQueueOnExit && !stationQueue.isEmpty())) {
                Order order;

                // Wait for an order, but periodically check shift status
                try {
                    order = stationQueue.poll(KitchenConfig.CHEF_POLL_INTERVAL_MS, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    // Do not abandon a shift because of an interruption
                    interrupted = true;
                    continue;
                }

                if (order == null) {
                    continue;
                }
                // An order has been taken for preparation
                kitchenStats.recordOrderStarted();
                log("started " + order.getStation() + " order #" + order.getOrderId());

                long cookingMinutes = ThreadLocalRandom.current().nextLong(
                        KitchenConfig.MIN_COOKING_MINUTES,
                        KitchenConfig.MAX_COOKING_MINUTES + 1L
                );

                long cookingTimeMs = cookingMinutes * KitchenConfig.SIMULATED_MINUTE_MS;
                // Complete the current order even if interrupted
                interrupted |= sleepUninterruptedly(cookingTimeMs);
                kitchenStats.recordCompletedOrder(order);
                log("completed order #" + order.getOrderId() + " (" + cookingMinutes + " simulated minutes)");
            }
        } finally {
            log("finished shift");
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // Finish the simulated cooking duration despite an interruption
    private boolean sleepUninterruptedly(long durationMs) {
        long remainingNanos = TimeUnit.MILLISECONDS.toNanos(durationMs);
        boolean interrupted = false;

        while (remainingNanos > 0) {
            long beforeSleep = System.nanoTime();
            try {
                TimeUnit.NANOSECONDS.sleep(remainingNanos);
            } catch (InterruptedException e) {
                interrupted = true;
            }
            long elapsed = System.nanoTime() - beforeSleep;
            remainingNanos = Math.max(0, remainingNanos - elapsed);
        }
        return interrupted;
    }

    private void log(String message) {
        if (displayActivity) {
            System.out.println("[CHEF] " + chefName + " " + message);
        }
    }
}
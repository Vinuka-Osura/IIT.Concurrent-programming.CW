package com.northbridge.kitchen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.BlockingQueue;

public class KitchenStats {

    // Overall order statistics
    private final LongAdder generatedOrders = new LongAdder();
    private final LongAdder acceptedOrders = new LongAdder();
    private final LongAdder rejectedOrders = new LongAdder();
    private final LongAdder inProgressOrders = new LongAdder();
    private final LongAdder completedOrders = new LongAdder();

    // Performance statistics
    private final LongAdder ordersReadyWithinTarget = new LongAdder();
    private final LongAdder totalTimeToReadyNanos = new LongAdder();

    // com.northbridge.kitchen.Station-specific statistics
    private final ConcurrentHashMap<Station, LongAdder> rejectedByStation = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Station, LongAdder> acceptedByStation = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Station, LongAdder> completedByStation = new ConcurrentHashMap<>();

    public KitchenStats() {

        // Initialise counters for every station
        for (Station station : Station.values()) {

            rejectedByStation.put(station, new LongAdder());
            acceptedByStation.put(station, new LongAdder());
            completedByStation.put(station, new LongAdder());
        }
    }

    public void recordGeneratedOrder() {
        generatedOrders.increment();
    }

    public void recordAcceptedOrder(Station station) {
        acceptedOrders.increment();
        acceptedByStation.get(station).increment();
    }

    public void recordRejectedOrder(Station station) {
        rejectedOrders.increment();
        rejectedByStation.get(station).increment();
    }

    public void recordOrderStarted() {
        inProgressOrders.increment();
    }

    public void recordCompletedOrder(Order order) {

        long timeToReady = System.nanoTime() - order.getCreatedAt();

        completedOrders.increment();
        completedByStation.get(order.getStation()).increment();
        totalTimeToReadyNanos.add(timeToReady);
        inProgressOrders.decrement();

        long targetNanos = KitchenConfig.ORDER_TARGET_MS * 1_000_000L;

        if (timeToReady <= targetNanos) {
            ordersReadyWithinTarget.increment();
        }
    }

    // Display final kitchen statistics
    public void displayResults(Map<Station, ? extends BlockingQueue<Order>> stationQueues) {

        long generated = generatedOrders.sum();
        long accepted = acceptedOrders.sum();
        long rejected = rejectedOrders.sum();
        long completed = completedOrders.sum();
        long inProgress = inProgressOrders.sum();

        long queued = 0;

        for (BlockingQueue<Order> queue : stationQueues.values()) {
            queued += queue.size();
        }

        double onTimePercentage = completed == 0
                ? 0.0
                : ordersReadyWithinTarget.sum() * 100.0 / completed;

        double averageReadyTimeMinutes = completed == 0
                ? 0.0
                : (totalTimeToReadyNanos.sum() / (double) completed) / (KitchenConfig.SIMULATED_MINUTE_MS * 1_000_000.0);

        System.out.println("\n========== KITCHEN STATISTICS ==========");

        System.out.println("Generated Orders       : " + generated);
        System.out.println("Accepted Orders        : " + accepted);
        System.out.println("Rejected Orders        : " + rejected);
        System.out.println("Completed Orders       : " + completed);
        System.out.println("Orders In Progress     : " + inProgress);
        System.out.println("Orders Still Queued    : " + queued);

        System.out.println("\ncom.northbridge.kitchen.Station Statistics:");

        for (Station station : Station.values()) {

            System.out.println("\n" + station);
            System.out.println("Accepted  : " + acceptedByStation.get(station).sum());
            System.out.println("Rejected  : " + rejectedByStation.get(station).sum());
            System.out.println("Completed : " + completedByStation.get(station).sum());
        }

        System.out.println("\nPerformance:");
        System.out.printf("Average Time to Ready : %.2f simulated minutes%n", averageReadyTimeMinutes);
        System.out.printf("Ready Within 15 Minutes : %.2f%%%n", onTimePercentage);
        System.out.println("Required Target          : 95%");

        // Verify order conservation
        boolean generationCorrect = generated == accepted + rejected;
        boolean processingCorrect = accepted == completed + queued + inProgress;

        System.out.println("\ncom.northbridge.kitchen.Order Accounting:");
        System.out.println("Generated = Accepted + Rejected : " + (generationCorrect ? "PASS" : "CHECK"));
        System.out.println("Accepted = Completed + Queued + In Progress : " + (processingCorrect ? "PASS" : "CHECK"));

        System.out.println("========================================");
    }
}
package com.northbridge.kitchen;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ThreadLocalRandom;

public class OrderGenerator implements Runnable {

    private static final Station[] STATIONS = Station.values();
    private final Map<Station, BlockingQueue<Order>> stationQueues;
    private final KitchenStats kitchenStats;
    private final boolean displayOrderArrivals;
    private volatile boolean running = true;
    private long nextOrderId = 1;

    public OrderGenerator(
            Map<Station, BlockingQueue<Order>> stationQueues,
            KitchenStats kitchenStats,
            boolean displayOrderArrivals
    ) {
        this.stationQueues = Map.copyOf(Objects.requireNonNull(stationQueues));
        this.kitchenStats = Objects.requireNonNull(kitchenStats);
        this.displayOrderArrivals = displayOrderArrivals;

        for (Station station : Station.values()) {

            if (!this.stationQueues.containsKey(station)) {
                throw new IllegalArgumentException("Missing queue for station: " + station);
            }
        }
    }

    @Override
    public void run() {
        while (running) {
            try {
                // Wait for a random arrival interval.
                long arrivalDelay = ThreadLocalRandom.current().nextLong(
                        KitchenConfig.MIN_ARRIVAL_MINUTES,
                        KitchenConfig.MAX_ARRIVAL_MINUTES + 1L
                ) * KitchenConfig.SIMULATED_MINUTE_MS;

                Thread.sleep(arrivalDelay);

                if (!running) {
                    break;
                }

                // Select a random station.
                Station station = STATIONS[ThreadLocalRandom.current().nextInt(STATIONS.length)];

                // Create a new order.
                Order order = new Order(nextOrderId++, station);
                kitchenStats.recordGeneratedOrder();
                // Attempt to insert the order into its station queue.
                BlockingQueue<Order> stationQueue = stationQueues.get(station);
                boolean accepted = stationQueue.offer(order);

                if (accepted) {
                    kitchenStats.recordAcceptedOrder(station);
                    if (displayOrderArrivals) {
                        System.out.println("[NEW ORDER] #" + order.getOrderId() + " - " + station + " order accepted.");
                    }

                } else {

                    kitchenStats.recordRejectedOrder(station);
                    // Notify the customer about the rejected order.
                    System.out.println("[ORDER REJECTED] #" + order.getOrderId() + " - " + station + " station queue is full.");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        System.out.println("[ORDER GENERATOR] Stopped.");
    }

    public void stopGenerating() {
        running = false;
    }
}
package com.northbridge.kitchen;

public final class KitchenConfig {

    // Simulation of time Set one real time 1 min to be 50ms in code
    public static final long SIMULATED_MINUTE_MS = 50;

    // Arrival interval
    public static final int MIN_ARRIVAL_MINUTES = 4;
    public static final int MAX_ARRIVAL_MINUTES = 7;

    // Cooking
    public static final int MIN_COOKING_MINUTES = 3;
    public static final int MAX_COOKING_MINUTES = 6;

    // Shifts
    public static final long SHIFT_DURATION_MS = 12 * 60 * SIMULATED_MINUTE_MS;

    // Order target 15 min to simulate
    public static final long ORDER_TARGET_MS = 15 * SIMULATED_MINUTE_MS;

    // Order queue capacity
    public static final int QUEUE_CAPACITY = 100;

    // shift status check time
    public static final long CHEF_POLL_INTERVAL_MS = 100;
}
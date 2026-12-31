package com.northbridge.kitchen;

public final class KitchenConfig {

    // Simulation time conversion
    public static final long SIMULATED_MINUTE_MS = 50;

    // com.northbridge.kitchen.Order arrival interval (simulated minutes)
    public static final int MIN_ARRIVAL_MINUTES = 4;
    public static final int MAX_ARRIVAL_MINUTES = 7;

    // Cooking duration (simulated minutes)
    public static final int MIN_COOKING_MINUTES = 3;
    public static final int MAX_COOKING_MINUTES = 6;

    // Shift duration (12 simulated hours)
    public static final long SHIFT_DURATION_MS =
            12 * 60 * SIMULATED_MINUTE_MS;

    // com.northbridge.kitchen.Order preparation target (15 simulated minutes)
    public static final long ORDER_TARGET_MS =
            15 * SIMULATED_MINUTE_MS;

    // Maximum waiting orders per station
    public static final int QUEUE_CAPACITY = 100;

    // How frequently an idle chef checks their shift status
    public static final long CHEF_POLL_INTERVAL_MS = 100;

}
package com.northbridge.kitchen;

public final class KitchenConfig {

    // Simulation of time Set one real time 1 min to be 50ms in code
    public static final long SIMULATED_MINUTE_MS = 50;

    // Arrival interval
    public static final int MIN_ARRIVAL_MINUTES = 4;
    public static final int MAX_ARRIVAL_MINUTES = 7;

    // Cooking time
    public static final int MIN_COOKING_MINUTES = 3;
    public static final int MAX_COOKING_MINUTES = 6;

    // Order queue capacity
    public static final int QUEUE_CAPACITY = 100;

    //=====================================================================
    // For Order Rejection testing — force queue overload
    // (This will fail the order ready in 15 min to fix this we need to increase the chef count because the fault is in the time taken for chefs to cook)
    // ====================================================================

//    // Arrival interval
//    public static final int MIN_ARRIVAL_MINUTES = 1;
//    public static final int MAX_ARRIVAL_MINUTES = 1;
//    // Cooking time
//    public static final int MIN_COOKING_MINUTES = 3;
//    public static final int MAX_COOKING_MINUTES = 6;
//    // Order queue capacity
//    public static final int QUEUE_CAPACITY = 5;

    //=====================================================================

    // Shifts
    public static final long SHIFT_DURATION_MS = 12 * 60 * SIMULATED_MINUTE_MS;

    // Order target 15 min to simulate
    public static final long ORDER_TARGET_MS = 15 * SIMULATED_MINUTE_MS;

    // shift status check time
    public static final long CHEF_POLL_INTERVAL_MS = 100;


}
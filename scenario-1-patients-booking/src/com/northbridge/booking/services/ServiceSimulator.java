package com.northbridge.booking.services;

import java.util.concurrent.ThreadLocalRandom;

public class ServiceSimulator {

    private static final long MIN_DELAY_MS = 200;
    private static final long MAX_DELAY_MS = 3000;
    private static final int FAILURE_RATE_PERCENT = 2;

    public static void simulate(String serviceName)
            throws InterruptedException {

        long delay = ThreadLocalRandom
                .current()
                .nextLong(MIN_DELAY_MS, MAX_DELAY_MS + 1);

        Thread.sleep(delay);

        if (ThreadLocalRandom .current().nextInt(100) < FAILURE_RATE_PERCENT) {
            throw new IllegalStateException(
                    serviceName + " service unavailable"
            );
        }
    }
}

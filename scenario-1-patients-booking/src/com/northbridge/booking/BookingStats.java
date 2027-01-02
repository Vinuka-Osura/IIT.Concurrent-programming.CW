package com.northbridge.booking;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

public class BookingStats {

    //Contents and variables
    private final LongAdder successfulBookings = new LongAdder();
    private final LongAdder failedBookings = new LongAdder();
    private final LongAdder notificationFailures = new LongAdder();
    private final ConcurrentHashMap<String, LongAdder> failureReasons = new ConcurrentHashMap<>();

    //Methods
    public void recordSuccessfulBooking() {
        successfulBookings.increment();
    }

    public void recordFailedBookings(String failedReason) {
        failedBookings.increment();
        failureReasons.computeIfAbsent(
                failedReason,
                ignoredKey  -> new LongAdder()
        ).increment();
    }

    public void recordNotificationFailure() {
        notificationFailures.increment();
    }

    public void displayFinalResults(long elapsedTime) {
        long successful = successfulBookings.sum();
        long failed = failedBookings.sum();
        long total = successful + failed;

        double successRate = total == 0
                ? 0.0
                :((double) successful * 100.00) / (double) total;

        double elapsedSeconds = elapsedTime / 1_000_000_000.0; //Given by nanos

        double throughput = elapsedSeconds == 0
                ? 0.0
                : total / elapsedSeconds;

        // Display section
        System.out.println("\n========== BOOKING STATISTICS ==========");

        System.out.println("Total Patients Processed : " + total);
        System.out.println("Successful Bookings      : " + successful);
        System.out.println("Failed Bookings          : " + failed);
        System.out.println("Notification Failures    : " + notificationFailures.sum());
        System.out.println("Total Failed             : " + (failed + notificationFailures.sum()));

        System.out.printf("Success Rate (APT)       : %.2f%%%n", successRate);
        System.out.printf("Total Execution Time     : %.2f seconds%n", elapsedSeconds);
        System.out.printf("Throughput               : %.2f bookings per second%n", throughput);

        if (!failureReasons.isEmpty()) {

            System.out.println("\nBooking Failure Breakdown:");

            Map<String, LongAdder> sortedReasons = new TreeMap<>(failureReasons);

            sortedReasons.forEach(
                    (reason, count) -> System.out.println(
                            reason + " : " + count.sum()
                    )
            );
        }

        System.out.println("========================================");
    }
}

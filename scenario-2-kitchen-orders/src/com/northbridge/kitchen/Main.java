package com.northbridge.kitchen;

import java.util.EnumMap;
import java.util.Map;
import java.util.Scanner;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

public class Main {

    private static final int DEFAULT_HANDOVERS = 2;
    private static final long HANDOVER_TIMEOUT_BUFFER_MS = 60_000;

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            // Set up methods
            int handovers = getHandoverCount(scanner);
            boolean displayActivity = getDisplayActivity(scanner);
            //actual run
            runKitchen(handovers, displayActivity);
        }
    }

    private static int getHandoverCount(Scanner scanner) {
        while (true) {
            System.out.println("\nSelect Simulation Duration:");
            System.out.println("1. Demonstration (2 automatic handovers: Day -> Night -> Day)");
            System.out.println("2. Custom number of handovers");
            System.out.print("Enter your choice: ");

            String choice = scanner.nextLine().trim();
            if (choice.equals("1")) {
                return DEFAULT_HANDOVERS;
            }
            if (choice.equals("2")) {
                while (true) {
                    System.out.print("Enter number of handovers: ");
                    try {
                        int count = Integer.parseInt(scanner.nextLine().trim());
                        if (count > 0) {
                            return count;
                        }
                    } catch (NumberFormatException ignored) {
                        // Show validation message below.
                    }
                    System.out.println("Enter a positive whole number.");
                }
            }
            System.out.println("Invalid choice. Select 1 or 2.");
        }
    }

    private static boolean getDisplayActivity(Scanner scanner) {
        while (true) {
            System.out.print("Display order and chef activity? (Y/n) [Y]: ");
            String choice = scanner.nextLine().trim();

            if (
                    choice.isEmpty()
                    || choice.equalsIgnoreCase("y")
                    || choice.equalsIgnoreCase("yes")
            ) {
                return true;
            }

            if (choice.equalsIgnoreCase("n") || choice.equalsIgnoreCase("no")) {
                return false;
            }

            System.out.println("Please enter Y or N.");
        }
    }

    private static void runKitchen(int plannedHandovers, boolean displayActivity) {
        Map<Station, BlockingQueue<Order>> stationQueues = createStationQueues();
        KitchenStats kitchenStats = new KitchenStats();

        OrderGenerator orderGenerator = new OrderGenerator(
                stationQueues,
                kitchenStats,
                displayActivity
        );

        Thread generatorThread = new Thread(orderGenerator, "Order-Generator");

        ShiftManager shiftManager = new ShiftManager(
                stationQueues,
                kitchenStats,
                KitchenConfig.SHIFT_DURATION_MS,
                plannedHandovers,
                displayActivity
        );

        long expectedDuration = Math.multiplyExact(
                KitchenConfig.SHIFT_DURATION_MS,
                (long) plannedHandovers
        );
        long waitTimeout = Math.addExact(
                expectedDuration,
                HANDOVER_TIMEOUT_BUFFER_MS
        );

        long startTime = System.nanoTime();
        boolean generatorStarted = false;
        boolean interrupted = false;

        System.out.println("\n========================================");
        System.out.println(" NORTH-BRIDGE STUDENTS' UNION - LATE PLATE KITCHEN");
        System.out.println("========================================");
        System.out.println("Active chefs per shift : 3");
        System.out.println("Simulated shift length : 12 hours");
        System.out.println("Real shift duration    : " + KitchenConfig.SHIFT_DURATION_MS + " ms");
        System.out.println("Planned handovers      : " + plannedHandovers);
        System.out.println("Queue capacity/station : " + KitchenConfig.QUEUE_CAPACITY);
        System.out.println("Activity output        : " + displayActivity);
        System.out.println("----------------------------------------");

        try {
            // Start chefs before enabling new order arrivals.
            shiftManager.start();

            generatorThread.start();
            generatorStarted = true;

            boolean handoversCompleted = shiftManager.awaitPlannedHandovers(
                    waitTimeout,
                    TimeUnit.MILLISECONDS
            );

            if (!handoversCompleted) {
                System.out.println("[WARNING] Not all planned handovers completed before timeout.");
            }

        } catch (InterruptedException e) {
            interrupted = true;
            System.out.println("[MAIN] Simulation interrupted. Starting graceful shutdown.");

        } finally {
            // Stop the producer first so no new orders arrive during final draining.
            orderGenerator.stopGenerating();

            if (generatorStarted && generatorThread.isAlive()) {
                generatorThread.interrupt();
            }
            if (generatorStarted) {
                interrupted |= joinUninterruptedly(generatorThread);
            }

            // Stop scheduled rotations and allow the final team to drain all queues.
            shiftManager.stopAndDrain();

            long elapsedTime = System.nanoTime() - startTime;

            kitchenStats.displayResults(stationQueues);
            System.out.printf("Total simulation runtime : %.2f seconds%n", elapsedTime / 1_000_000_000.0);
            System.out.println("Late Plate Kitchen simulation completed.");

            if (interrupted || Thread.currentThread().isInterrupted()) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static Map<Station, BlockingQueue<Order>> createStationQueues() {
        Map<Station, BlockingQueue<Order>> queues = new EnumMap<>(Station.class);

        for (Station station : Station.values()) {
            queues.put(station,new ArrayBlockingQueue<>(KitchenConfig.QUEUE_CAPACITY));
        }

        return Map.copyOf(queues);
    }

    private static boolean joinUninterruptedly(Thread thread) {
        boolean interrupted = false;

        while (thread.isAlive()) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }

        return interrupted;
    }
}

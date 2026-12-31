package com.northbridge.kitchen;

import java.util.*;
import java.util.concurrent.*;

public class ShiftManager {

    private static final int CHEFS_PER_SHIFT = Station.values().length;
    private final Map<Station, BlockingQueue<Order>> stationQueues;
    private final KitchenStats kitchenStats;
    private final long shiftDurationMillis;
    private final boolean displayChefActivity;
    private final ScheduledExecutorService scheduler;
    private final Object lifecycleLock = new Object();
    private ChefTeam activeTeam;
    private ScheduledFuture<?> rotationTask;
    private boolean running = false;

    public ShiftManager(
            Map<Station, BlockingQueue<Order>> stationQueues,
            KitchenStats kitchenStats,
            boolean displayChefActivity)
    {

        this(
                stationQueues,
                kitchenStats,
                KitchenConfig.SHIFT_DURATION_MS,
                displayChefActivity
        );
    }

    // Allows shorter shifts for testing
    public ShiftManager(
            Map<Station, BlockingQueue<Order>> stationQueues,
            KitchenStats kitchenStats,
            long shiftDurationMillis,
            boolean displayChefActivity) {

        Objects.requireNonNull(stationQueues, "stationQueues");

        this.kitchenStats = Objects.requireNonNull(kitchenStats);
        if (shiftDurationMillis <= 0) {
            throw new IllegalArgumentException("Shift duration must be positive.");
        }
        this.shiftDurationMillis = shiftDurationMillis;
        this.displayChefActivity = displayChefActivity;
        // Create an immutable mapping of the shared station queues
        EnumMap<Station, BlockingQueue<Order>> queueCopy = new EnumMap<>(Station.class);

        for (Station station : Station.values()) {

            BlockingQueue<Order> queue = stationQueues.get(station);
            if (queue == null) {
                throw new IllegalArgumentException("Missing queue for " + station);
            }
            queueCopy.put(station, queue);
        }

        this.stationQueues = Map.copyOf(queueCopy);
        // One scheduler is sufficient for shift management
        this.scheduler = Executors.newSingleThreadScheduledExecutor(task -> new Thread(task, "Kitchen-Shift-Scheduler"));
    }

    // Start the initial day shift and schedule automatic rotations
    public void start() {

        boolean interrupted = false;

        synchronized (lifecycleLock) {

            if (running) {
                throw new IllegalStateException("com.northbridge.kitchen.ShiftManager has already started.");
            }

            running = true;
            // Create the initial day team
            activeTeam = createTeam("DAY");
            interrupted = activeTeam.wasInterruptedWhileStarting;
            // Allow the initial team to start cooking
            activeTeam.releaseStartGate();
            // Schedule automatic 12-hour shift rotations
            rotationTask = scheduler.scheduleAtFixedRate(
                    this::rotateSafely,
                    shiftDurationMillis,
                    shiftDurationMillis,
                    TimeUnit.MILLISECONDS
            );

            System.out.println("[SHIFT] DAY team started.");
        }

        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    // Create and start three chefs for a shift
    private ChefTeam createTeam(String shiftName) {

        CountDownLatch readySignal = new CountDownLatch(CHEFS_PER_SHIFT);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Chef> chefs = new ArrayList<>();
        List<Thread> threads = new ArrayList<>();

        for (Station station : Station.values()) {

            String chefName = shiftName + "-" + station + "-com.northbridge.kitchen.Chef";
            Chef chef = new Chef(
                    chefName,
                    station,
                    stationQueues.get(station),
                    kitchenStats,
                    readySignal,
                    startGate,
                    displayChefActivity
            );

            Thread thread = new Thread(chef, chefName);
            chefs.add(chef);
            threads.add(thread);
            thread.start();
        }

        // Wait until all three chefs have started
        boolean interrupted = awaitUninterruptibly(readySignal);

        return new ChefTeam(
                shiftName,
                chefs,
                threads,
                startGate,
                interrupted
        );
    }

    // Perform a scheduled shift rotation
    private void rotateSafely() {

        boolean interrupted = false;
        synchronized (lifecycleLock) {
            if (!running || activeTeam == null) {
                return;
            }

            String nextShift = activeTeam.shiftName.equals("DAY")
                    ? "NIGHT"
                    : "DAY";

            System.out.println("\n[SHIFT] Preparing incoming " + nextShift + " team.");

            // Step 1: Prepare the incoming team
            ChefTeam incomingTeam = createTeam(nextShift);
            interrupted |= incomingTeam.wasInterruptedWhileStarting;
            // Step 2: Ask the outgoing team to finish
            ChefTeam outgoingTeam = activeTeam;
            outgoingTeam.requestShiftEnd();
            // Step 3: Wait for all outgoing chefs
            interrupted |= outgoingTeam.joinAllUninterruptibly();
            // Step 4: Release the incoming team
            incomingTeam.releaseStartGate();

            activeTeam = incomingTeam;

            System.out.println("[SHIFT] HANDOVER COMPLETE - " + nextShift + " team active."
            );
            printQueueSizes();
        }

        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    // Final kitchen shutdown: process every accepted order
    // Call only after the order generator has stopped and joined.
    public void stopAndDrain() {

        boolean interrupted = false;
        synchronized (lifecycleLock) {
            running = false;

            if (rotationTask != null) {
                rotationTask.cancel(false);
            }

            scheduler.shutdown();

            if (activeTeam != null) {

                // Final team processes all remaining orders
                activeTeam.requestFinalDrain();

                interrupted |=
                        activeTeam.joinAllUninterruptibly();

                activeTeam = null;
            }
        }

        // Wait for scheduler termination
        while (true) {

            try {

                if (scheduler.awaitTermination(
                        1, TimeUnit.SECONDS)) {
                    break;
                }

            } catch (InterruptedException e) {

                interrupted = true;
            }
        }

        if (interrupted) {
            Thread.currentThread().interrupt();
        }

        System.out.println(
                "[SHIFT] Kitchen chefs have completed final drain."
        );
    }

    private void printQueueSizes() {

        for (Station station : Station.values()) {

            System.out.println(
                    "[SHIFT] " + station
                            + " orders waiting: "
                            + stationQueues.get(station).size()
            );
        }
    }

    // Wait for a latch without abandoning the team if interrupted
    private static boolean awaitUninterruptibly(CountDownLatch latch) {

        boolean interrupted = false;

        while (true) {

            try {

                latch.await();

                return interrupted;

            } catch (InterruptedException e) {

                interrupted = true;
            }
        }
    }

    // Represents one complete chef team
    private static final class ChefTeam {

        private final String shiftName;
        private final List<Chef> chefs;
        private final List<Thread> threads;
        private final CountDownLatch startGate;
        private final boolean wasInterruptedWhileStarting;

        private ChefTeam(
                String shiftName,
                List<Chef> chefs,
                List<Thread> threads,
                CountDownLatch startGate,
                boolean wasInterruptedWhileStarting)
        {
            this.shiftName = shiftName;
            this.chefs = List.copyOf(chefs);
            this.threads = List.copyOf(threads);
            this.startGate = startGate;
            this.wasInterruptedWhileStarting = wasInterruptedWhileStarting;
        }

        private void releaseStartGate() {
            startGate.countDown();
        }

        private void requestShiftEnd() {
            chefs.forEach(Chef::requestShiftEnd);
        }

        private void requestFinalDrain() {
            chefs.forEach(Chef::requestFinalDrain);
        }

        // Wait for every chef, preserving interruption status
        private boolean joinAllUninterruptibly() {

            boolean interrupted = false;

            for (Thread thread : threads) {
                while (true) {
                    try {
                        thread.join();
                        break;

                    } catch (InterruptedException e) {
                        interrupted = true;
                    }
                }
            }
            return interrupted;
        }
    }
}
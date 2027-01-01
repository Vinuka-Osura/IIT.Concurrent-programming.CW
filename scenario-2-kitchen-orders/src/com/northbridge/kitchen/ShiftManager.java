package com.northbridge.kitchen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public class ShiftManager {

    private static final int CHEFS_PER_SHIFT = Station.values().length;

    private final Map<Station, BlockingQueue<Order>> stationQueues;
    private final KitchenStats kitchenStats;
    private final long shiftDurationMillis;
    private final boolean displayChefActivity;
    private final CountDownLatch handoverCountComplete;


    private final ScheduledExecutorService scheduler;
    private final Object lifecycleLock = new Object();

    private ChefTeam activeTeam;
    private ScheduledFuture<?> rotationTask;
    private boolean running = false;

    public ShiftManager(
            Map<Station, BlockingQueue<Order>> stationQueues,
            KitchenStats kitchenStats,
            long shiftDurationMillis,
            int plannedHandovers,
            boolean displayChefActivity
    ) {
        Objects.requireNonNull(stationQueues, "stationQueues");
        this.kitchenStats = Objects.requireNonNull(kitchenStats);

        if (shiftDurationMillis <= 0) {
            throw new IllegalArgumentException("Shift duration must be positive.");
        }
        if (plannedHandovers <= 0) {
            throw new IllegalArgumentException("At least one handover is required.");
        }

        this.shiftDurationMillis = shiftDurationMillis;
        this.displayChefActivity = displayChefActivity;
        this.handoverCountComplete = new CountDownLatch(plannedHandovers);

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
        this.scheduler = Executors.newSingleThreadScheduledExecutor(task -> new Thread(task, "Kitchen-Shift-Scheduler"));
    }

    // Start the initial day shift and schedule automatic rotations
    public void start() {
        boolean interrupted;

        synchronized (lifecycleLock) {
            if (running) {
                throw new IllegalStateException("ShiftManager has already started.");
            }

            //Start firs team and start them
            running = true;
            activeTeam = createTeam("DAY");
            interrupted = activeTeam.interruptedWhileStarting;
            activeTeam.releaseStartGate();

            // Schedule 12-hour shifts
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

    private ChefTeam createTeam(String shiftName) {
        CountDownLatch readySignal = new CountDownLatch(CHEFS_PER_SHIFT);
        CountDownLatch startGate = new CountDownLatch(1);

        List<Chef> chefs = new ArrayList<>();
        List<Thread> threads = new ArrayList<>();

        for (Station station : Station.values()) {
            String chefName = shiftName + "-" + station + "-Chef";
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
        boolean interrupted = awaitUninterruptedly(readySignal);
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
        try {
            boolean interrupted = false;

            synchronized (lifecycleLock) {
                if (!running || activeTeam == null) {
                    return;
                }

                String nextShift = activeTeam.shiftName.equals("DAY")
                        ? "NIGHT"
                        : "DAY";
                System.out.println("\n[SHIFT] Preparing incoming " + nextShift + " team.");

                // 1. Prepare the incoming team
                ChefTeam incomingTeam = createTeam(nextShift);
                interrupted |= incomingTeam.interruptedWhileStarting;

                // 2. Ask the outgoing team to finish
                ChefTeam outgoingTeam = activeTeam;
                outgoingTeam.requestShiftEnd();

                // 3. Wait for all outgoing chefs
                interrupted |= outgoingTeam.joinAllUninterruptedly();

                // 4. Release the incoming team
                incomingTeam.releaseStartGate();
                activeTeam = incomingTeam;

                System.out.println("[SHIFT] HANDOVER COMPLETE - " + nextShift + " team active.");
                printQueueSizes();

                // This is for the demonstration purposes (set how many shifts
                handoverCountComplete.countDown();
                if (handoverCountComplete.getCount() == 0 && rotationTask != null) {
                    // Stop future rotations once the requested demonstration is complete.
                    rotationTask.cancel(false);
                }

            }

            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        } catch (RuntimeException e) {
            System.out.println("[SHIFT] Rotation failed: " + e);
        }
    }

    public boolean awaitPlannedHandovers(long timeout, TimeUnit unit)
            throws InterruptedException {
        return handoverCountComplete.await(timeout, unit);
    }

    // Kitchen shutdown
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
                interrupted |= activeTeam.joinAllUninterruptedly();
                activeTeam = null;
            }
        }

        // Wait for scheduler termination
        while (true) {
            try {
                if (scheduler.awaitTermination(1, TimeUnit.SECONDS)) {
                    break;
                }
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }

        if (interrupted) {
            Thread.currentThread().interrupt();
        }

        System.out.println("[SHIFT] Kitchen chefs have completed final drain.");
    }

    private void printQueueSizes() {
        for (Station station : Station.values()) {
            System.out.println("[SHIFT] " + station + " orders waiting: " + stationQueues.get(station).size());
        }
    }

    // Wait for a latch without abandoning the team if interrupted
    private static boolean awaitUninterruptedly(CountDownLatch latch) {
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
        private final boolean interruptedWhileStarting;

        private ChefTeam(
                String shiftName,
                List<Chef> chefs,
                List<Thread> threads,
                CountDownLatch startGate,
                boolean interruptedWhileStarting
        ) {
            this.shiftName = shiftName;
            this.chefs = List.copyOf(chefs);
            this.threads = List.copyOf(threads);
            this.startGate = startGate;
            this.interruptedWhileStarting = interruptedWhileStarting;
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
        private boolean joinAllUninterruptedly() {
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
package com.northbridge.booking;

import com.northbridge.booking.services.*;

import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NewBookingSystem {

    private static final int  DEFAULT_PATIENT_COUNT = 10_000;

    public static void main(String[] args) {

        int patientCount = getPatientCount();
        boolean displayIndividualResults = true;

        // Shared statistics object
        BookingStats bookingStats = new BookingStats();

        // Shared service objects
        PatientRecordsService patientRecordsService = new PatientRecordsService();
        ClinicSchedulingService clinicSchedulingService = new ClinicSchedulingService();
        NotificationService notificationService = new NotificationService();

        System.out.println("========================================");
        System.out.println(" NORTH-BRIDGE PATIENT BOOKING SYSTEM");
        System.out.println("========================================");
        System.out.println("Patients to process : " + patientCount);
        System.out.println("Individual results  : " + displayIndividualResults);
        System.out.println("Execution model     : Virtual Threads");
        System.out.println("----------------------------------------");

        long startTime = System.nanoTime();

        // Create and manage virtual threads

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

            for (int i = 1; i <= patientCount; i++) {

                String patientId = "PAT-" + i;

                BookingTask bookingTask = new BookingTask(
                        patientId,
                        displayIndividualResults,
                        patientRecordsService,
                        clinicSchedulingService,
                        notificationService,
                        bookingStats
                );

                executor.execute(bookingTask);
            }
        }

        // Waits for submitted tasks to complete

        long elapsedTime = System.nanoTime() - startTime;

        bookingStats.displayFinalResults(elapsedTime);

        System.out.println("\nBooking system processing complete. Have a nice Day");
    }

    private static int getPatientCount() {

        try (Scanner scanner = new Scanner(System.in)) {

            while (true) {

                System.out.println("\nSelect Booking Workload:");
                System.out.println("1. Default (10,000 patients)");
                System.out.println("2. Custom patient count");
                System.out.print("Enter your choice: ");

                String choice = scanner.nextLine().trim();

                if (choice.equals("1")) {
                    return DEFAULT_PATIENT_COUNT;
                }

                if (choice.equals("2")) {
                    while (true) {

                        System.out.print("Enter patient count: ");
                        String input = scanner.nextLine().trim();

                        try {
                            int count = Integer.parseInt(input);
                            if (count > 0) {
                                return count;
                            }

                        } catch (NumberFormatException ignore) {}

                        System.out.println("Please enter a valid positive whole number.");
                    }
                }

                System.out.println("Invalid choice. Please select 1 or 2.");
            }
        }
    }
}
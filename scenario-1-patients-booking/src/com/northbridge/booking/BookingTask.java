package com.northbridge.booking;

import com.northbridge.booking.services.*;

public class BookingTask implements Runnable {

    private final String patientId;
    private final boolean displayIndResults;

    private final PatientRecordsService patientRecordsService;
    private final ClinicSchedulingService clinicSchedulingService;
    private final NotificationService notificationService;
    private final BookingStats bookingStats;

    public BookingTask(
            String patientId,
            boolean displayIndResults,
            PatientRecordsService patientRecordsService,
            ClinicSchedulingService clinicSchedulingService,
            NotificationService notificationService,
            BookingStats bookingStats
    ) {
        this.patientId = patientId;
        this.displayIndResults = displayIndResults;
        this.patientRecordsService = patientRecordsService;
        this.clinicSchedulingService = clinicSchedulingService;
        this.notificationService = notificationService;
        this.bookingStats = bookingStats;
    }

    @Override
    public void run() {

        String appointmentReference;

        //1: Validate the patient and reserve appointment
        try {
            //1.1 Validate
            patientRecordsService.validatePatient(patientId);
            //1.2 Appointment
            appointmentReference = clinicSchedulingService.reserveAppointment(patientId);

            if (appointmentReference == null || appointmentReference.isBlank()) {
                throw new IllegalStateException("Appointment reference was not generated");
            }

            bookingStats.recordSuccessfulBooking();
            log("[APT SUCCESS] " + patientId + " - Appointment: " + appointmentReference + " - Waiting to Notify");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            bookingStats.recordFailedBookings("Interrupted before appointment reservation");
            log("[FAILED] " + patientId + " - Booking interrupted");
            return;

        } catch (RuntimeException e) {
            String reason = getErrorMessage(e);
            bookingStats.recordFailedBookings(reason);
            log("[FAILED] " + patientId + " - " + reason);
            return;
        }

        // 2: Send appointment confirmation
        try {
            notificationService.sendConfirmation(patientId, appointmentReference);
            log("[SUCCESS] " + patientId + " - Appointment: " + appointmentReference + " - Confirmation sent");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            bookingStats.recordNotificationFailure();
            log("[BOOKED - NOTIFICATION FAILED] " + patientId + " - Confirmation interrupted");

        } catch (RuntimeException e) {
            bookingStats.recordNotificationFailure();
            log("[BOOKED - NOTIFICATION FAILED] " + patientId+ " - " + getErrorMessage(e));
        }
    }

    // Helper Methods
    private String getErrorMessage(RuntimeException e) {
        return e.getMessage() == null
                ? e.getClass().getSimpleName()
                : e.getMessage();
    }

    private void log(String message) {
        if (displayIndResults) {
            System.out.println(message);
        }
    }

}

package com.northbridge.booking.services;

public class NotificationService {
    public void sendConfirmation(String ignoredPatientId, String ignoredAppointmentReference) throws InterruptedException {

        ServiceSimulator.simulate("Notification");

    }
}

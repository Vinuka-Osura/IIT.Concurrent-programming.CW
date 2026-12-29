package com.northbridge.booking.services;

public class ClinicSchedulingService {

    public String reserveAppointment(String patientId) throws InterruptedException {

        ServiceSimulator.simulate("Clinic Scheduling");
        return "APT-" + patientId;

    }

}

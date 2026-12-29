package com.northbridge.booking.services;

public class PatientRecordsService {
    public void validatePatient(String ignoredPatientId) throws InterruptedException {

        ServiceSimulator.simulate("Patient Records");

    }
}

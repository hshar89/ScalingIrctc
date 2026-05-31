package org.learning.dbEntity;

import java.util.UUID;

public class Passenger {
    private UUID passengerId;
    private UUID userId;
    private String firstName;
    private String lastName;
    private Short age;
    private Gender gender;

    public enum Gender {
        M, F
    }

    public Passenger() {
    }

    public Passenger(UUID passengerId, UUID userId, String firstName, String lastName, Short age, Gender gender) {
        this.passengerId = passengerId;
        this.userId = userId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.age = age;
        this.gender = gender;
    }

    public UUID getPassengerId() {
        return passengerId;
    }

    public void setPassengerId(UUID passengerId) {
        this.passengerId = passengerId;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public Short getAge() {
        return age;
    }

    public void setAge(Short age) {
        this.age = age;
    }

    public Gender getGender() {
        return gender;
    }

    public void setGender(Gender gender) {
        this.gender = gender;
    }
}

package org.learning.model;

import java.util.UUID;

public class WaitingRoomResult {
    private String waitroomId;
    private Status status;
    private Long position;
    private String message;

    public enum Status {
        QUEUED,
        READY
    }

    public WaitingRoomResult() {
    }

    public WaitingRoomResult(String waitroomId, Status status, Long position, String message) {
        this.waitroomId = waitroomId;
        this.status = status;
        this.position = position;
        this.message = message;
    }

    public String getWaitroomId() {
        return waitroomId;
    }

    public void setWaitroomId(String waitroomId) {
        this.waitroomId = waitroomId;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public Long getPosition() {
        return position;
    }

    public void setPosition(Long position) {
        this.position = position;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}

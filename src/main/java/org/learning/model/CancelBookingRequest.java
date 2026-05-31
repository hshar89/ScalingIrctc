package org.learning.model;

import java.util.List;
import java.util.UUID;

public class CancelBookingRequest {
    private UUID userId;
    private UUID bookingId;
    private List<UUID> bookingDetailIds;

    public CancelBookingRequest() {
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
    }

    public List<UUID> getBookingDetailIds() {
        return bookingDetailIds;
    }

    public void setBookingDetailIds(List<UUID> bookingDetailIds) {
        this.bookingDetailIds = bookingDetailIds;
    }
}

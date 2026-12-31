package com.northbridge.kitchen;

public class Order {

    private final long orderId;
    private final Station station;
    private final long createdAt;

    public Order(long orderId, Station station) {
        this.orderId = orderId;
        this.station = station;
        this.createdAt = System.nanoTime();
    }

    public long getOrderId() {
        return orderId;
    }

    public Station getStation() {
        return station;
    }

    public long getCreatedAt() {
        return createdAt;
    }

}

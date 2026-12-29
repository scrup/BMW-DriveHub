package tn.esprit.eventservice.dto;

public record EventCoordinates(Double latitude, Double longitude) {

    public boolean valid() {
        return isInRange(latitude, 90) && isInRange(longitude, 180);
    }

    private static boolean isInRange(Double value, int limit) {
        return value != null && Double.isFinite(value) && Math.abs(value) <= limit;
    }
}

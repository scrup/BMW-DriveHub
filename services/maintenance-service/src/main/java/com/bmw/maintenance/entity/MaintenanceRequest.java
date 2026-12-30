package com.bmw.maintenance.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.bmw.maintenance.event.MaintenanceCompletedEvent;
import com.bmw.maintenance.dto.TechnicianWorkReport;

@Document(collection = "maintenance_requests")
public class MaintenanceRequest {

    @Id
    private String id;

    @Indexed
    private String vehicleId;
    private String vehicleModel;

    @Indexed
    private String clientId;

    private String description;
    private MaintenanceType maintenanceType;

    @Indexed
    private MaintenancePriority priority;

    @Indexed
    private MaintenanceStatus status;

    @Indexed
    private String technicianId;

    private Instant scheduledDate;
    private Instant completionDate;
    private BigDecimal cost;
    private String technicianReport;
    private TechnicianWorkReport workReport;
    private Instant createdAt;
    private Instant updatedAt;
    private MaintenanceCompletedEvent completionEvent;
    private boolean completionEventPublished;

    public MaintenanceRequest() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(String vehicleId) {
        this.vehicleId = vehicleId;
    }

    public String getVehicleModel() {
        return vehicleModel;
    }

    public void setVehicleModel(String vehicleModel) {
        this.vehicleModel = vehicleModel;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public MaintenanceType getMaintenanceType() {
        return maintenanceType;
    }

    public void setMaintenanceType(MaintenanceType maintenanceType) {
        this.maintenanceType = maintenanceType;
    }

    public MaintenancePriority getPriority() {
        return priority;
    }

    public void setPriority(MaintenancePriority priority) {
        this.priority = priority;
    }

    public MaintenanceStatus getStatus() {
        return status;
    }

    public void setStatus(MaintenanceStatus status) {
        this.status = status;
    }

    public String getTechnicianId() {
        return technicianId;
    }

    public void setTechnicianId(String technicianId) {
        this.technicianId = technicianId;
    }

    public Instant getScheduledDate() {
        return scheduledDate;
    }

    public void setScheduledDate(Instant scheduledDate) {
        this.scheduledDate = scheduledDate;
    }

    public Instant getCompletionDate() {
        return completionDate;
    }

    public void setCompletionDate(Instant completionDate) {
        this.completionDate = completionDate;
    }

    public BigDecimal getCost() {
        return cost;
    }

    public void setCost(BigDecimal cost) {
        this.cost = cost;
    }

    public String getTechnicianReport() {
        return technicianReport;
    }

    public void setTechnicianReport(String technicianReport) {
        this.technicianReport = technicianReport;
    }

    public TechnicianWorkReport getWorkReport() {
        return workReport;
    }

    public void setWorkReport(TechnicianWorkReport workReport) {
        this.workReport = workReport;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public MaintenanceCompletedEvent getCompletionEvent() {
        return completionEvent;
    }

    public void setCompletionEvent(MaintenanceCompletedEvent completionEvent) {
        this.completionEvent = completionEvent;
    }

    public boolean isCompletionEventPublished() {
        return completionEventPublished;
    }

    public void setCompletionEventPublished(boolean completionEventPublished) {
        this.completionEventPublished = completionEventPublished;
    }
}

package com.saketh.backupsmonitor.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Data
@NoArgsConstructor
public class BackupTask {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Application Name is required")
    private String backupName;

    @NotBlank(message = "Server IP is required")
    @Pattern(regexp = "^(?:[0-9]{1,3}\\.){3}[0-9]{1,3}$", message = "Invalid IP format")
    private String serverIp;

    @NotBlank(message = "Directory Path is required")
    private String directoryPath;

    @NotBlank(message = "File Pattern is required")
    private String fileNamePattern;

    @NotBlank(message = "Schedule Type is required")
    @Column(length = 1000) // Increase capacity for long remarks
    private String scheduleType;

    @NotBlank(message = "Target Time is required")
    private String targetTime;

    @Min(value = 1, message = "Day must be at least 1")
    @Max(value = 31, message = "Day cannot exceed 31")
    private Integer dayOfMonth;

    private Double sizeMb;

    @NotNull(message = "Start Date is required")
    private LocalDate startDate;

    private String cronTime;
    private String actualServerIp;
    private Boolean skipWeekends;
    private String status;          
    private String message;
    private LocalDateTime lastChecked;

    public String getFormattedSize() {
        if (sizeMb == null || sizeMb == 0) return "0.000 MB";
        if (sizeMb >= 1024) return String.format("%.3f GB", sizeMb / 1024.0);
        return String.format("%.3f MB", sizeMb);
    }
    public Long getId() {
        return this.id;
    }
}
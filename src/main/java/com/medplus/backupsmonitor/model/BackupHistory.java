package com.saketh.backupsmonitor.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Data
@NoArgsConstructor
public class BackupHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long taskId;           
    private String backupName;
    private String status;         
    private Double sizeMb;         
    private LocalDate executionDate; 
    private LocalDateTime checkedAt;
    @Column(length = 1000) // Increase capacity for long remarks
    private String message;
    private boolean overridden = false; // Lombok generates isOverridden()

    public String getFormattedSize() {
        if (sizeMb == null || sizeMb == 0) return "0.000 MB";
        if (sizeMb >= 1024) return String.format("%.3f GB", sizeMb / 1024.0);
        return String.format("%.3f MB", sizeMb);
    }
}
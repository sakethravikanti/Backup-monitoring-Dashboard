package com.saketh.backupsmonitor.model;

import java.time.LocalDate;
import lombok.Data;

@Data
public class ReportRequest {
    private LocalDate startDate;
    private LocalDate endDate;
}
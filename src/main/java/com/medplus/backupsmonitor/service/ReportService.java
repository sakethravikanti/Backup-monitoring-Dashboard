package com.saketh.backupsmonitor.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.saketh.backupsmonitor.model.BackupHistory;
import com.saketh.backupsmonitor.model.BackupTask;
import com.saketh.backupsmonitor.repository.BackupHistoryRepository;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ReportService {

    @Autowired
    private BackupHistoryRepository historyRepository;

    public byte[] generateBackupReport(BackupTask task, LocalDate start, LocalDate end) throws IOException {
    	log.info("Generating Excel report for [{}] from {} to {}", task.getBackupName(), start, end);
    	if (start.isAfter(end)) {
            LocalDate temp = start;
            start = end;
            end = temp;
        }
        // Use try-with-resources to prevent memory leaks if an exception occurs
        try (Workbook workbook = new XSSFWorkbook(); 
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            
            Sheet sheet = workbook.createSheet("Backup Report");

            // 1. Title Row
            Row titleRow = sheet.createRow(0);
            Cell titleCell = titleRow.createCell(0);
            String titleText = String.format("\"%s\" backup history (%s to %s)", 
                               task.getBackupName(), start, end);
            titleCell.setCellValue(titleText);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 4));

            // 2. Metadata Section (with null safety)
            createMetadataRow(sheet, 1, "Storage Server:", task.getServerIp(), "Source IP:", task.getActualServerIp());
            createMetadataRow(sheet, 2, "Schedule:", task.getScheduleType(), "Cron:", task.getCronTime());
            createMetadataRow(sheet, 3, "Target Time:", task.getTargetTime(), "", "");

            // 3. Table Header
            Row headerRow = sheet.createRow(5);
            String[] headers = {"S.No", "Date", "File Expected", "Size", "Status"};
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            // 4. Populate Data
            List<BackupHistory> logs = historyRepository.findByTaskIdAndExecutionDateBetweenOrderByExecutionDateAsc(task.getId(), start, end);
            int rowNum = 6;
            int serialNo = 1;

            if (logs.isEmpty()) {
                Row emptyRow = sheet.createRow(rowNum);
                emptyRow.createCell(0).setCellValue("No records found for this period.");
            }

            for (BackupHistory log : logs) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(serialNo++);
                row.createCell(1).setCellValue(log.getExecutionDate().toString());
                
                String expectedFile = task.getFileNamePattern()
                        .replace("{yyyy-MM-dd}", log.getExecutionDate().toString())
                        .replace("{yyyyMMdd}", log.getExecutionDate().toString().replace("-", ""));
                row.createCell(2).setCellValue(expectedFile);
                
                // Use formatted size for the report
                row.createCell(3).setCellValue(log.getFormattedSize());
                
                String displayStatus = "DATA_MISMATCH".equals(log.getStatus()) ? "SIZE MISMATCH" : log.getStatus();
                row.createCell(4).setCellValue(displayStatus);
            }

            for (int i = 0; i < headers.length; i++) { sheet.autoSizeColumn(i); }

            workbook.write(out);
            log.info("Report generated successfully for task ID: {}", task.getId());
            return out.toByteArray();
        } catch (Exception e) {
        	log.error("Failed to generate report for task [{}]: {}", task.getBackupName(), e.getMessage());
            throw new IOException("Failed to generate Excel report due to internal error.");
        }
    }

    private void createMetadataRow(Sheet sheet, int rowIdx, String L1, String V1, String L2, String V2) {
        Row row = sheet.createRow(rowIdx);
        row.createCell(0).setCellValue(L1);
        row.createCell(1).setCellValue(V1 != null ? V1 : "N/A");
        row.createCell(3).setCellValue(L2);
        row.createCell(4).setCellValue(V2 != null ? V2 : "");
    }
}
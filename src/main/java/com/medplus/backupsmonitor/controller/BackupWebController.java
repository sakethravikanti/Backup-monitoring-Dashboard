package com.saketh.backupsmonitor.controller;

import com.saketh.backupsmonitor.model.BackupHistory;
import com.saketh.backupsmonitor.model.BackupTask;
import com.saketh.backupsmonitor.repository.BackupHistoryRepository;
import com.saketh.backupsmonitor.repository.BackupRepository;
import com.saketh.backupsmonitor.service.BackupCheckerService;
import com.saketh.backupsmonitor.service.BackupService;
import com.saketh.backupsmonitor.service.ReportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;
import static com.saketh.backupsmonitor.constants.AppConstants.*;

@Controller
public class BackupWebController {

    @Autowired private BackupService service;
    @Autowired private BackupRepository repository;
    @Autowired private BackupHistoryRepository historyRepository;
    @Autowired private BackupCheckerService checkerService;
    @Autowired private ReportService reportService;

    @GetMapping("/")
    public String showDashboard(Model model) {
        model.addAttribute("backups", service.getAllBackups());
        return "dashboard";
    }

    @GetMapping("/dashboard/sync")
    public String manualSyncAll() {
        checkerService.checkCurrentStatus();
        return "redirect:/";
    }

    @GetMapping("/add-backup")
    public String showAddForm(Model model) {
        model.addAttribute("task", new BackupTask());
        return "add-backup";
    }

    @PostMapping("/save-backup")
    public String saveBackup(@Valid @ModelAttribute("task") BackupTask task, 
                             BindingResult result, 
                             Model model) {
        
        // If server-side validation fails
        if (result.hasErrors()) {
            // Re-render the form with error messages
            return "add-backup";
        }

        BackupTask savedTask = repository.save(task);
        checkerService.syncHistory(savedTask);
        
        return "redirect:/";
    }

    @GetMapping("/details/{id}")
    public String showDetails(@PathVariable Long id, 
                              @RequestParam(required = false) LocalDate startDate,
                              @RequestParam(required = false) LocalDate endDate,
                              Model model) {
        BackupTask task = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Backup Task not found: " + id));
        
        if (startDate == null || endDate == null) {
            if (SCHEDULE_DAILY.equalsIgnoreCase(task.getScheduleType())) {
                startDate = LocalDate.now().withDayOfMonth(1);
                endDate = LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth());
            } else {
                endDate = LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth());
                startDate = LocalDate.now().minusMonths(3).withDayOfMonth(1);
            }
        }

        List<BackupHistory> history = historyRepository.findByTaskIdAndExecutionDateBetweenOrderByExecutionDateDesc(id, startDate, endDate);

        model.addAttribute("task", task);
        model.addAttribute("history", history);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        return "backup-details";
    }

    @GetMapping("/details/{id}/sync")
    public String manualSyncTask(@PathVariable Long id,
                                 @RequestParam(required = false) LocalDate startDate,
                                 @RequestParam(required = false) LocalDate endDate) {
        BackupTask task = repository.findById(id).orElseThrow();
        if (startDate != null && endDate != null) {
            checkerService.syncHistoryForRange(task, startDate, endDate);
            return "redirect:/details/" + id + "?startDate=" + startDate + "&endDate=" + endDate;
        } else {
            checkerService.syncHistory(task);
            return "redirect:/details/" + id;
        }
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        BackupTask task = repository.findById(id).orElseThrow();
        model.addAttribute("task", task);
        return "add-backup";
    }

    @PostMapping("/delete/{id}")
    public String deleteTask(@PathVariable Long id) {
        repository.deleteById(id);
        return "redirect:/";
    }

    /**
     * Refactored: Returns ResponseEntity instead of void.
     * Fixed message overwriting bug.
     */
    @PostMapping("/history/override/{id}")
    @ResponseBody
    public ResponseEntity<Void> toggleOverride(@PathVariable Long id, 
                                               @RequestParam String status, 
                                               @RequestParam(required = false) String remarks) {
        BackupHistory history = historyRepository.findById(id).orElseThrow();
        BackupTask task = repository.findById(history.getTaskId()).orElseThrow();

        String finalMessage = (remarks == null || remarks.trim().isEmpty()) 
                ? MSG_MANUAL_OVERRIDE_PREFIX + status 
                : remarks;

        history.setOverridden(true);
        history.setStatus(status);
        history.setMessage(finalMessage);
        historyRepository.save(history);

        LocalDate currentExpectedDate = checkerService.calculateCurrentTargetDate(task);
        if (history.getExecutionDate().equals(currentExpectedDate)) {
            task.setStatus(status);
            task.setMessage(finalMessage);
            repository.save(task);
        }
        
        return ResponseEntity.ok().build();
    }
    @GetMapping("/server/{ip}")
    public String showServerBackups(@PathVariable String ip, Model model) {
        // Fetch all tasks matching the IP from the repository
        List<BackupTask> tasks = repository.findByServerIp(ip);
        
        // Add data to the model for Thymeleaf
        model.addAttribute("serverIp", ip);
        model.addAttribute("backups", tasks);
        
        // Returns the server-details.html template
        return "server-details";
    }

    /**
     * Refactored: Returns ResponseEntity instead of void.
     */
    @PostMapping("/history/override/{id}/reset")
    @ResponseBody
    public ResponseEntity<Void> resetOverride(@PathVariable Long id) {
        BackupHistory history = historyRepository.findById(id).orElseThrow();
        checkerService.refreshHistoryRecord(history); 
        return ResponseEntity.ok().build();
    }

    @PostMapping("/reports/download/{id}")
    public ResponseEntity<byte[]> downloadReport(@PathVariable Long id, 
                                                 @RequestParam LocalDate startDate, 
                                                 @RequestParam LocalDate endDate) throws IOException {
        BackupTask task = repository.findById(id).orElseThrow();
        byte[] excelContent = reportService.generateBackupReport(task, startDate, endDate);
        String fileName = task.getBackupName().replaceAll("\\s+", "_") + "_Report.xlsx";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excelContent);
    }
}
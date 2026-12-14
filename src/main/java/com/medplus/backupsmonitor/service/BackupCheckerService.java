package com.saketh.backupsmonitor.service;

import static com.saketh.backupsmonitor.constants.AppConstants.*; // Use static import for cleaner code

import com.saketh.backupsmonitor.model.BackupTask;
import com.saketh.backupsmonitor.model.BackupHistory;
import com.saketh.backupsmonitor.repository.BackupRepository;
import com.saketh.backupsmonitor.repository.BackupHistoryRepository;
import com.jcraft.jsch.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class BackupCheckerService {

    @Autowired private BackupRepository repository;
    @Autowired private BackupHistoryRepository historyRepository;

    @Value("${ssh.username}") private String sshUsername;
    @Value("${ssh.password}") private String sshPassword;

    @Scheduled(fixedRate = 600000)
    public void checkCurrentStatus() {
        List<BackupTask> tasks = repository.findAll();
        for (BackupTask task : tasks) {
            try {
                if (task.getServerIp() == null || task.getDirectoryPath() == null) {
                log.warn("Skipping task [{}]: Missing IP or Directory Path", task.getBackupName());
                continue; 
                }
                log.debug("Checking status for task: {}", task.getBackupName());
                LocalDate targetDate = calculateCurrentTargetDate(task);
                Optional<BackupHistory> existingHistory = historyRepository.findByTaskIdAndExecutionDate(task.getId(), targetDate);
                
                if (existingHistory.isPresent() && existingHistory.get().isOverridden()) {
                    syncOverrideToTask(task, existingHistory.get());
                    continue; 
                }

                if (existingHistory.isEmpty() || !STATUS_SUCCESS.equals(existingHistory.get().getStatus())) {
                    String filename = formatFilename(task, targetDate);
                    Object[] result = performSshCheck(task, filename);
                    updateTaskStatus(task, result, targetDate);
                } else {
                    syncTaskToHistory(task, existingHistory.get());
                }
            } catch (Exception e) {
            	log.error("CRITICAL ERROR for task [{}]: {}", task.getBackupName(), e.getMessage(), e);
            }
        }
    }

    private void syncTaskToHistory(BackupTask task, BackupHistory history) {
        task.setStatus(history.getStatus());
        task.setSizeMb(history.getSizeMb());
        task.setMessage(history.getMessage());
    }

    public void syncHistory(BackupTask task) {
        LocalDate latestExpectedDate = calculateCurrentTargetDate(task);
        int lookback = SCHEDULE_DAILY.equalsIgnoreCase(task.getScheduleType()) ? 30 : 4;

        // If user provided a start date, adjust lookback to respect it (with safety cap)
        if (task.getStartDate() != null) {
            if (SCHEDULE_DAILY.equalsIgnoreCase(task.getScheduleType())) {
                long days = ChronoUnit.DAYS.between(task.getStartDate(), latestExpectedDate);
                lookback = Math.max(lookback, (int) Math.min(days + 1, 90));
            } else {
                long months = ChronoUnit.MONTHS.between(task.getStartDate(), latestExpectedDate);
                lookback = Math.max(lookback, (int) Math.min(months + 1, 12));
            }
        }
        
        for (int i = 0; i < lookback; i++) {
            LocalDate pastDate = SCHEDULE_DAILY.equalsIgnoreCase(task.getScheduleType()) 
                ? latestExpectedDate.minusDays(i) 
                : latestExpectedDate.minusMonths(i).withDayOfMonth(task.getDayOfMonth());

            if (task.getStartDate() != null && pastDate.isBefore(task.getStartDate())) continue; 

            Optional<BackupHistory> hist = historyRepository.findByTaskIdAndExecutionDate(task.getId(), pastDate);
            
            if (hist.isPresent() && hist.get().isOverridden()) {
                if (i == 0) syncOverrideToTask(task, hist.get());
                continue;
            }

            if (hist.isEmpty() || !STATUS_SUCCESS.equals(hist.get().getStatus())) {
                String filename = formatFilename(task, pastDate);
                Object[] result = performSshCheck(task, filename);
                updateTaskStatus(task, result, pastDate); 
            } else if (i == 0) {
                syncTaskToHistory(task, hist.get());
                repository.save(task); 
            }
        }
    }

   public void syncHistoryForRange(BackupTask task, LocalDate start, LocalDate end) {
        log.info("Performing range sync for task [{}] from {} to {}", task.getBackupName(), start, end);
        
        // CRITICAL BOUNDARY CHECK: Never allow sync execution for dates beyond the latest expected date
        LocalDate latestExpectedDate = calculateCurrentTargetDate(task);
        if (end.isAfter(latestExpectedDate)) {
            log.info("Capping sync end date from {} to {} to prevent future execution false-failures.", end, latestExpectedDate);
            end = latestExpectedDate;
        }

        if (start.isAfter(end)) return;

        LocalDate current = end;
        while (!current.isBefore(start)) {
            boolean isApplicable = false;
            if (SCHEDULE_DAILY.equalsIgnoreCase(task.getScheduleType())) {
                isApplicable = true;
            } else if (SCHEDULE_MONTHLY.equalsIgnoreCase(task.getScheduleType())) {
                isApplicable = (current.getDayOfMonth() == task.getDayOfMonth());
            }

            if (isApplicable && (task.getStartDate() == null || !current.isBefore(task.getStartDate()))) {
                Optional<BackupHistory> hist = historyRepository.findByTaskIdAndExecutionDate(task.getId(), current);
                
                // Only sync if record is missing or not successful and not manually overridden
                if (hist.isEmpty() || (!hist.get().isOverridden() && !STATUS_SUCCESS.equals(hist.get().getStatus()))) {
                    String filename = formatFilename(task, current);
                    Object[] result = performSshCheck(task, filename);
                    updateTaskStatus(task, result, current);
                }
            }
            current = current.minusDays(1);
        }
    }

    private void syncOverrideToTask(BackupTask task, BackupHistory history) {
        task.setStatus(history.getStatus());
        task.setMessage(history.getMessage()); 
        task.setSizeMb(history.getSizeMb());
        task.setLastChecked(LocalDateTime.now());
        repository.save(task);
    }

    private void updateTaskStatus(BackupTask task, Object[] result, LocalDate targetDate) {
    String status = (String) result[0];
    Double currentSizeMb = (Double) result[1];

    // 1. Intercept Weekend Skip Logic FIRST
    boolean isWeekend = targetDate.getDayOfWeek() == DayOfWeek.SATURDAY || targetDate.getDayOfWeek() == DayOfWeek.SUNDAY;
    boolean shouldSkipWeekend = Boolean.TRUE.equals(task.getSkipWeekends()) && isWeekend;

    if (shouldSkipWeekend) {
        // If it's a weekend and skip is enabled, treat it as a clean SUCCESS regardless of SSH results
        status = STATUS_SUCCESS;
        // Keep the actual size if a file was found, otherwise default to 0.0
        if (currentSizeMb == null || currentSizeMb < 0) {
            currentSizeMb = 0.0;
        }
    } 
    // 2. Only perform data mismatch evaluation on regular tracking days
    else if (STATUS_SUCCESS.equals(status)) {
        Optional<BackupHistory> previousRecord = historyRepository
                .findTopByTaskIdAndStatusAndExecutionDateBeforeOrderByExecutionDateDesc(
                        task.getId(), STATUS_SUCCESS, targetDate);

        if (previousRecord.isPresent()) {
            Double prevSize = previousRecord.get().getSizeMb();
            // Using your roundToTwoDecimals helper method for precise matching
            if (prevSize != null && prevSize > 0 && roundToTwoDecimals(currentSizeMb) < roundToTwoDecimals(prevSize)) {
                status = STATUS_DATA_MISMATCH;
            }
        }
    }

    task.setStatus(status);
    task.setSizeMb(currentSizeMb);
    task.setLastChecked(LocalDateTime.now());

    // 3. Dynamic Status Messaging Block
    if (STATUS_UNREACHABLE.equals(status)) {
        task.setMessage(MSG_NETWORK_ERROR);
    } else if (STATUS_DATA_MISMATCH.equals(status)) {
        task.setMessage(MSG_SIZE_WARNING);
    } else if (STATUS_SUCCESS.equals(status)) {
        if (shouldSkipWeekend) {
            task.setMessage("Weekend - Backup Skipped");
        } else {
            task.setMessage("Backup verified. Size: " + formatDisplaySize(currentSizeMb));
        }
    } else {
        task.setMessage(MSG_FILE_NOT_FOUND);
    }

    saveToHistory(task, status, currentSizeMb, targetDate);
    repository.save(task);
}

    private double roundToTwoDecimals(Double value) {
        if (value == null) return 0.0;
        return Math.round(value * 100.0) / 100.0;
    }

    public void refreshHistoryRecord(BackupHistory history) {
        BackupTask task = repository.findById(history.getTaskId()).orElseThrow();
        String filename = formatFilename(task, history.getExecutionDate());
        Object[] result = performSshCheck(task, filename);
        String actualStatus = (String) result[0];
        Double actualSize = (Double) result[1];
        
        if (STATUS_SUCCESS.equals(actualStatus)) {
            Optional<BackupHistory> prev = historyRepository
                .findTopByTaskIdAndStatusAndExecutionDateBeforeOrderByExecutionDateDesc(
                    task.getId(), STATUS_SUCCESS, history.getExecutionDate());
            
            if (prev.isPresent() && prev.get().getSizeMb() > 0) {
                if (Math.round(actualSize) < Math.round(prev.get().getSizeMb())) {
                    actualStatus = STATUS_DATA_MISMATCH;
                }
            }
        }
        
        history.setStatus(actualStatus);
        history.setSizeMb(actualSize);
        history.setOverridden(false);
        history.setCheckedAt(LocalDateTime.now());
        
        history.setMessage(STATUS_SUCCESS.equals(actualStatus) ? MSG_RESTORED_SUCCESS : MSG_RESTORED_PREFIX + actualStatus);
        
        historyRepository.save(history);
        
        if (history.getExecutionDate().equals(LocalDate.now())) {
            task.setStatus(actualStatus);
            task.setSizeMb(actualSize);
            task.setLastChecked(LocalDateTime.now());
            repository.save(task);
        }
    }

    private Object[] performSshCheck(BackupTask task, String filename) {
    	log.info("Initiating SSH check for {} on server {}", filename, task.getServerIp());
        JSch jsch = new JSch();
        Session session = null;
        try {
            session = jsch.getSession(sshUsername, task.getServerIp(), 22);
            session.setPassword(sshPassword);
            session.setConfig("StrictHostKeyChecking", "no");
            session.connect(3000);

            ChannelExec channel = (ChannelExec) session.openChannel("exec");
            String path = task.getDirectoryPath().endsWith("/") ? task.getDirectoryPath() : task.getDirectoryPath() + "/";
            String command = "ls " + path + filename + " 2>/dev/null | head -n 1 | xargs stat -c%s";
            log.debug("Executing command: {}", command);
            channel.setCommand(command);
            channel.connect();

            java.io.InputStream in = channel.getInputStream();
            StringBuilder output = new StringBuilder();
            byte[] tmp = new byte[1024];
            long startTime = System.currentTimeMillis();
            
            while (System.currentTimeMillis() - startTime < 5000) {
                while (in.available() > 0) {
                    int i = in.read(tmp, 0, 1024);
                    output.append(new String(tmp, 0, i));
                }
                if (channel.isClosed()) break;
                Thread.sleep(100);
            }

            String response = output.toString().trim();
            if (!response.isEmpty() && response.matches("\\d+")) {
            	
                double bytes = Double.parseDouble(response);
                log.info("SSH Check SUCCESS: Found {} (Size: {} MB)", filename, bytes / (1024 * 1024));
                return new Object[]{STATUS_SUCCESS, bytes / (1024 * 1024)};
            }
            log.warn("SSH Check FAILED: File {} not found on {}", filename, task.getServerIp());
            return new Object[]{STATUS_FAILED, 0.0};

        } catch (JSchException e) {
        	log.error("SSH Connection Error for {}: {}", task.getServerIp(), e.getMessage());
            return new Object[]{STATUS_UNREACHABLE, 0.0};
        } catch (Exception e) {
            return new Object[]{STATUS_FAILED, 0.0};
        } finally {
            if (session != null) session.disconnect();
        }
    }

    public LocalDate calculateCurrentTargetDate(BackupTask task) {
        LocalDateTime now = LocalDateTime.now();
        LocalTime targetTime = LocalTime.parse(task.getTargetTime());
        LocalDate today = LocalDate.now();

        if (SCHEDULE_DAILY.equalsIgnoreCase(task.getScheduleType())) {
            return now.toLocalTime().isBefore(targetTime) ? today.minusDays(1) : today;
        } else {
            LocalDate targetThisMonth = today.withDayOfMonth(Math.min(task.getDayOfMonth(), today.lengthOfMonth()));
            if (today.isBefore(targetThisMonth) || (today.isEqual(targetThisMonth) && now.toLocalTime().isBefore(targetTime))) {
                return targetThisMonth.minusMonths(1);
            }
            return targetThisMonth;
        }
    }

    private String formatFilename(BackupTask task, LocalDate date) {
        String pattern = task.getFileNamePattern();
        if (pattern.contains(PATTERN_DATE_DASH)) {
            pattern = pattern.replace(PATTERN_DATE_DASH, date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")));
        }
        if (pattern.contains(PATTERN_DATE_COMPACT)) {
            pattern = pattern.replace(PATTERN_DATE_COMPACT, date.format(DateTimeFormatter.ofPattern("yyyyMMdd")));
        }
        return pattern;
    }

    private String formatDisplaySize(Double sizeMb) {
        if (sizeMb == null || sizeMb == 0) return "0 MB";
        return (sizeMb >= 1024) ? String.format("%.3f GB", sizeMb / 1024.0) : String.format("%.3f MB", sizeMb);
    }

    private void saveToHistory(BackupTask task, String status, Double sizeMb, LocalDate date) {
        BackupHistory history = historyRepository.findByTaskIdAndExecutionDate(task.getId(), date).orElse(new BackupHistory());
        if (history.isOverridden()) return; 
        history.setTaskId(task.getId());
        history.setBackupName(task.getBackupName());
        history.setStatus(status);
        history.setSizeMb(sizeMb);
        history.setExecutionDate(date);
        history.setCheckedAt(LocalDateTime.now());
        historyRepository.save(history);
    }
}
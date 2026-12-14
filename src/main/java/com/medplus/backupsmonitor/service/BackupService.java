package com.saketh.backupsmonitor.service;

import com.saketh.backupsmonitor.model.BackupTask;
import com.saketh.backupsmonitor.repository.BackupRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class BackupService {

    @Autowired
    private BackupRepository repository;

    // Save or Update a backup status
    public BackupTask saveBackupStatus(BackupTask task) {
        return repository.save(task);
    }

    // Get all backups for the dashboard
    public List<BackupTask> getAllBackups() {
        return repository.findAll();
    }
}
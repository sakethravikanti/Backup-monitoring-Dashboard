package com.saketh.backupsmonitor.repository;


import com.saketh.backupsmonitor.model.BackupTask;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BackupRepository extends JpaRepository<BackupTask, Long> {

	    List<BackupTask> findByServerIp(String serverIp);

}
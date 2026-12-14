package com.saketh.backupsmonitor.repository;


import com.saketh.backupsmonitor.model.BackupHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BackupHistoryRepository extends JpaRepository<BackupHistory, Long> {

    // Find if a record already exists for a specific day so we update it instead of duplicating
    Optional<BackupHistory> findByTaskIdAndExecutionDate(Long taskId, LocalDate executionDate);

    // Fetch history for the last 30 days
    @Query("SELECT h FROM BackupHistory h WHERE h.taskId = :taskId AND h.executionDate >= :sinceDate ORDER BY h.executionDate DESC")
    List<BackupHistory> findLast30Days(@Param("taskId") Long taskId, @Param("sinceDate") LocalDate sinceDate);

    // Fetch history for the last 4 months
    @Query("SELECT h FROM BackupHistory h WHERE h.taskId = :taskId AND h.executionDate >= :sinceDate ORDER BY h.executionDate DESC")
    List<BackupHistory> findLast4Months(@Param("taskId") Long taskId, @Param("sinceDate") LocalDate sinceDate);
    
    void deleteByExecutionDateBefore(LocalDate cutoff);
    
    Optional<BackupHistory> findTopByTaskIdAndStatusAndExecutionDateBeforeOrderByExecutionDateDesc(
            Long taskId, String status, LocalDate date);
    List<BackupHistory> findByTaskIdAndExecutionDateBetween(Long taskId, LocalDate start, LocalDate end);
    
    List<BackupHistory> findByTaskIdAndExecutionDateBetweenOrderByExecutionDateDesc(
    	    Long taskId, 
    	    LocalDate start, 
    	    LocalDate end
    	);

	List<BackupHistory> findByTaskIdAndExecutionDateBetweenOrderByExecutionDateAsc(Long id, LocalDate start,
			LocalDate end);
}
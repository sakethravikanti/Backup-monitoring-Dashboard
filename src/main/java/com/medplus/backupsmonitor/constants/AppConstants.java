package com.saketh.backupsmonitor.constants;

public class AppConstants {
    
    // Schedule Types
    public static final String SCHEDULE_DAILY = "DAILY";
    public static final String SCHEDULE_MONTHLY = "MONTHLY";
    
    // Status Types
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_UNREACHABLE = "UNREACHABLE";
    public static final String STATUS_DATA_MISMATCH = "DATA_MISMATCH";
    
    // Message Templates
    public static final String MSG_NETWORK_ERROR = "Network Error: Connection failed.";
    public static final String MSG_SIZE_WARNING = "Warning: Size decreased vs previous backup!";
    public static final String MSG_FILE_NOT_FOUND = "File not found on server.";
    public static final String MSG_RESTORED_SUCCESS = "Restored from server: Success";
    public static final String MSG_RESTORED_PREFIX = "Restored from server: ";
    public static final String MSG_MANUAL_OVERRIDE_PREFIX = "Manual override: ";

    // Patterns
    public static final String PATTERN_DATE_DASH = "{yyyy-MM-dd}";
    public static final String PATTERN_DATE_COMPACT = "{yyyyMMdd}";
}
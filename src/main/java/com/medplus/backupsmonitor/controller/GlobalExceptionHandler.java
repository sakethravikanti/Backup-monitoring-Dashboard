package com.saketh.backupsmonitor.controller;

import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import lombok.extern.slf4j.Slf4j;
@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler({RuntimeException.class, IllegalArgumentException.class})
    public String handleNotFound(Exception ex, RedirectAttributes redirectAttributes) {
        log.warn("Resource not found or bad request: {}", ex.getMessage());
        redirectAttributes.addFlashAttribute("errorMessage", "⚠️ " + ex.getMessage());
        return "redirect:/";
    }

    @ExceptionHandler(Exception.class)
    public String handleGlobalError(Exception ex, Model model) {
        log.error("UNEXPECTED SYSTEM FAILURE: ", ex); // This captures the full stack trace
        
        model.addAttribute("errorTitle", "System Error");
        model.addAttribute("message", "Something went wrong on our end.");
        return "error";
    }
}
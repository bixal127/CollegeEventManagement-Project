package com.campusevents.scheduler;

import com.campusevents.service.ReminderService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReminderScheduler {

    private final ReminderService reminderService;

    public ReminderScheduler(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${app.reminders.interval:PT15M}")
    public void run() {
        reminderService.sendDueReminders();
    }
}

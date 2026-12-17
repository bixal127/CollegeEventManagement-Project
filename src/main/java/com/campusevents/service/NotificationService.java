package com.campusevents.service;

import com.campusevents.domain.Event;
import com.campusevents.domain.Notification;
import com.campusevents.domain.NotificationType;
import com.campusevents.domain.User;
import com.campusevents.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.List;

/**
 * Creates in-app notifications and, when asked, matching emails.
 * Emails are only sent after the surrounding transaction commits, so nobody is emailed
 * about a registration or change that was rolled back.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final MailService mailService;

    public NotificationService(NotificationRepository notificationRepository, MailService mailService) {
        this.notificationRepository = notificationRepository;
        this.mailService = mailService;
    }

    @Transactional
    public void notify(User user, Event event, NotificationType type, String title, String message, boolean email) {
        notifyAll(List.of(user), event, type, title, message, email);
    }

    @Transactional
    public void notifyAll(Collection<User> users, Event event, NotificationType type,
                          String title, String message, boolean email) {
        if (users.isEmpty()) {
            return;
        }
        notificationRepository.saveAll(users.stream()
                .map(user -> new Notification(user, event, type, title, message))
                .toList());
        if (email) {
            List<String> recipients = users.stream().map(User::getEmail).toList();
            afterCommit(() -> recipients.forEach(to -> mailService.send(to, title, message)));
        }
    }

    @Transactional(readOnly = true)
    public Page<Notification> forUser(Long userId, int page) {
        return notificationRepository.findAllByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(page, 20));
    }

    @Transactional(readOnly = true)
    public List<Notification> latestForUser(Long userId) {
        return notificationRepository.findTop5ByUserIdOrderByCreatedAtDescIdDesc(userId);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public void markAllRead(Long userId) {
        notificationRepository.markAllRead(userId);
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}

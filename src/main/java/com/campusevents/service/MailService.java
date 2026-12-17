package com.campusevents.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends plain-text emails in the background. When mail is disabled (the default for local
 * development) the email is written to the log instead, so the app works without an SMTP server.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final boolean enabled;
    private final String from;
    private final String baseUrl;

    public MailService(ObjectProvider<JavaMailSender> mailSender,
                       @Value("${app.mail.enabled:false}") boolean enabled,
                       @Value("${app.mail.from}") String from,
                       @Value("${app.base-url}") String baseUrl) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.baseUrl = baseUrl;
    }

    @Async
    public void send(String to, String subject, String body) {
        String text = body + "\n\n--\nCampusEvents · " + baseUrl
                + "\nYou are receiving this because you have an account on CampusEvents.";
        JavaMailSender sender = mailSender.getIfAvailable();
        if (!enabled || sender == null) {
            log.info("[mail disabled] To: {} | Subject: {}\n{}", to, subject, text);
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject("[CampusEvents] " + subject);
            message.setText(text);
            sender.send(message);
        } catch (MailException ex) {
            // A failed email must never break the user's action; the in-app notification still exists.
            log.warn("Could not send email to {}: {}", to, ex.getMessage());
        }
    }
}

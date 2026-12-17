package com.campusevents.service;

import com.campusevents.domain.Feedback;
import com.campusevents.domain.Registration;
import com.campusevents.domain.RegistrationStatus;
import com.campusevents.dto.FeedbackForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.repository.FeedbackRepository;
import com.campusevents.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/** Only people who were actually checked in can rate an event, once. */
@Service
public class FeedbackService {

    private final FeedbackRepository feedbackRepository;
    private final RegistrationRepository registrationRepository;

    public FeedbackService(FeedbackRepository feedbackRepository, RegistrationRepository registrationRepository) {
        this.feedbackRepository = feedbackRepository;
        this.registrationRepository = registrationRepository;
    }

    @Transactional
    public void submit(Long eventId, Long userId, FeedbackForm form) {
        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, userId)
                .filter(r -> r.getStatus() == RegistrationStatus.ATTENDED)
                .orElseThrow(() -> new BusinessException("Only people who attended the event can leave feedback"));
        if (feedbackRepository.existsByEventIdAndUserId(eventId, userId)) {
            throw new BusinessException("You have already left feedback for this event");
        }
        String comment = StringUtils.hasText(form.getComment()) ? form.getComment().trim() : null;
        feedbackRepository.save(new Feedback(registration.getEvent(), registration.getUser(), form.getRating(), comment));
    }

    @Transactional(readOnly = true)
    public boolean canLeaveFeedback(Long eventId, Long userId) {
        boolean attended = registrationRepository.findByEventIdAndUserId(eventId, userId)
                .map(r -> r.getStatus() == RegistrationStatus.ATTENDED)
                .orElse(false);
        return attended && !feedbackRepository.existsByEventIdAndUserId(eventId, userId);
    }

    @Transactional(readOnly = true)
    public List<Feedback> forEvent(Long eventId) {
        return feedbackRepository.findAllByEventIdOrderByCreatedAtDesc(eventId);
    }

    @Transactional(readOnly = true)
    public Double averageRating(Long eventId) {
        return feedbackRepository.averageRating(eventId);
    }
}

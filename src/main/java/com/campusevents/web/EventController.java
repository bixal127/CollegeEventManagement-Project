package com.campusevents.web;

import com.campusevents.domain.Event;
import com.campusevents.domain.EventCategory;
import com.campusevents.domain.Registration;
import com.campusevents.dto.FeedbackForm;
import com.campusevents.security.AppUserDetails;
import com.campusevents.service.EventService;
import com.campusevents.service.FeedbackService;
import com.campusevents.service.RegistrationService;
import com.campusevents.service.UserService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/events")
public class EventController {

    private final EventService eventService;
    private final RegistrationService registrationService;
    private final FeedbackService feedbackService;
    private final UserService userService;
    private final Clock clock;

    public EventController(EventService eventService, RegistrationService registrationService,
                           FeedbackService feedbackService, UserService userService, Clock clock) {
        this.eventService = eventService;
        this.registrationService = registrationService;
        this.feedbackService = feedbackService;
        this.userService = userService;
        this.clock = clock;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String q,
                       @RequestParam(required = false) EventCategory category,
                       @RequestParam(defaultValue = "false") boolean past,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        Page<Event> events = eventService.search(q, category, past, Math.max(page, 0));
        model.addAttribute("events", events);
        model.addAttribute("seats", registrationService.seatsTakenByEvent(
                events.getContent().stream().map(Event::getId).toList()));
        model.addAttribute("categories", EventCategory.values());
        model.addAttribute("q", q);
        model.addAttribute("category", category);
        model.addAttribute("past", past);
        return "events/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        Event event = eventService.getForViewing(id, me.getId());
        LocalDateTime now = LocalDateTime.now(clock);
        Registration registration = registrationService.findForUser(id, me.getId()).orElse(null);

        model.addAttribute("event", event);
        model.addAttribute("now", now);
        model.addAttribute("registration", registration);
        model.addAttribute("waitlistPosition", registration == null ? 0 : registrationService.waitlistPosition(registration));
        model.addAttribute("seatsTaken", registrationService.seatsTaken(id));
        model.addAttribute("waitlistSize", registrationService.waitlistSize(id));
        model.addAttribute("canManage", eventService.canManage(event, userService.get(me.getId())));
        model.addAttribute("feedback", feedbackService.forEvent(id));
        model.addAttribute("averageRating", feedbackService.averageRating(id));
        model.addAttribute("canLeaveFeedback", feedbackService.canLeaveFeedback(id, me.getId()));
        if (!model.containsAttribute("feedbackForm")) {
            model.addAttribute("feedbackForm", new FeedbackForm());
        }
        return "events/detail";
    }

    @PostMapping("/{id}/register")
    public String register(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        Registration registration = registrationService.register(id, me.getId());
        redirect.addFlashAttribute("success", switch (registration.getStatus()) {
            case REGISTERED -> "You're registered! Your QR ticket is in My Registrations.";
            case WAITLISTED -> "The event is full, so you've been added to the waitlist. "
                    + "We'll notify you if a seat opens up.";
            default -> "Registration saved.";
        });
        return "redirect:/events/" + id;
    }

    @PostMapping("/{id}/cancel-registration")
    public String cancelRegistration(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                                     RedirectAttributes redirect) {
        registrationService.cancel(id, me.getId());
        redirect.addFlashAttribute("success", "Your registration was cancelled.");
        return "redirect:/events/" + id;
    }

    @PostMapping("/{id}/feedback")
    public String feedback(@PathVariable Long id, @Valid @ModelAttribute("feedbackForm") FeedbackForm form,
                           BindingResult result, @AuthenticationPrincipal AppUserDetails me,
                           RedirectAttributes redirect) {
        if (result.hasErrors()) {
            redirect.addFlashAttribute("error", result.getAllErrors().getFirst().getDefaultMessage());
            return "redirect:/events/" + id + "#feedback";
        }
        feedbackService.submit(id, me.getId(), form);
        redirect.addFlashAttribute("success", "Thanks for your feedback!");
        return "redirect:/events/" + id + "#feedback";
    }
}

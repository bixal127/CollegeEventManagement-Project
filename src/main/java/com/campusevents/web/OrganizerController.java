package com.campusevents.web;

import com.campusevents.domain.Event;
import com.campusevents.domain.EventCategory;
import com.campusevents.domain.Registration;
import com.campusevents.dto.EventForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.security.AppUserDetails;
import com.campusevents.service.EventService;
import com.campusevents.service.RegistrationService;
import com.campusevents.service.ReportService;
import com.campusevents.service.VenueService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** Event management for faculty and admins: create, edit, cancel, participants and QR check-in. */
@Controller
@RequestMapping("/organizer")
public class OrganizerController {

    private final EventService eventService;
    private final VenueService venueService;
    private final RegistrationService registrationService;
    private final ReportService reportService;
    private final Clock clock;

    public OrganizerController(EventService eventService, VenueService venueService,
                               RegistrationService registrationService, ReportService reportService, Clock clock) {
        this.eventService = eventService;
        this.venueService = venueService;
        this.registrationService = registrationService;
        this.reportService = reportService;
        this.clock = clock;
    }

    @GetMapping("/events")
    public String myEvents(@AuthenticationPrincipal AppUserDetails me, Model model) {
        List<Event> events = eventService.createdBy(me.getId());
        model.addAttribute("events", events);
        model.addAttribute("seats", registrationService.seatsTakenByEvent(events.stream().map(Event::getId).toList()));
        model.addAttribute("now", LocalDateTime.now(clock));
        return "organizer/events";
    }

    // ------------------------------------------------------------------ create / edit

    @GetMapping("/events/new")
    public String newEvent(Model model) {
        EventForm form = new EventForm();
        LocalDateTime start = LocalDateTime.now(clock).plusDays(7).withHour(10).withMinute(0).withSecond(0).withNano(0);
        form.setStartTime(start);
        form.setEndTime(start.plusHours(2));
        return showForm(model, form, null);
    }

    @PostMapping("/events/new")
    public String create(@Valid @ModelAttribute("form") EventForm form, BindingResult result,
                         @AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return showForm(model, form, null);
        }
        try {
            Event event = eventService.create(form, me.getId());
            redirect.addFlashAttribute("success", event.isPublished()
                    ? "Event published. Everyone has been notified."
                    : "Event submitted. An administrator will review it shortly.");
            return "redirect:/events/" + event.getId();
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return showForm(model, form, null);
        }
    }

    @GetMapping("/events/{id}/edit")
    public String edit(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        Event event = eventService.getForManaging(id, me.getId());
        return showForm(model, EventForm.from(event), event);
    }

    @PostMapping("/events/{id}/edit")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") EventForm form, BindingResult result,
                         @AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes redirect) {
        Event event = eventService.getForManaging(id, me.getId());
        if (result.hasErrors()) {
            return showForm(model, form, event);
        }
        try {
            eventService.update(id, form, me.getId());
            redirect.addFlashAttribute("success", "Event updated. Registered attendees were told about any venue or time change.");
            return "redirect:/events/" + id;
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return showForm(model, form, event);
        }
    }

    @PostMapping("/events/{id}/cancel")
    public String cancel(@PathVariable Long id, @RequestParam(required = false) String reason,
                         @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        eventService.cancel(id, me.getId(), reason);
        redirect.addFlashAttribute("success", "Event cancelled. Registered attendees have been notified.");
        return "redirect:/events/" + id;
    }

    private String showForm(Model model, EventForm form, Event event) {
        model.addAttribute("form", form);
        model.addAttribute("event", event);
        model.addAttribute("venues", venueService.active());
        model.addAttribute("categories", EventCategory.values());
        return "organizer/event-form";
    }

    // ------------------------------------------------------------------ participants & check-in

    @GetMapping("/events/{id}/participants")
    public String participants(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        Event event = eventService.getForManaging(id, me.getId());
        List<Registration> registrations = registrationService.participants(id, me.getId());
        model.addAttribute("event", event);
        model.addAttribute("registrations", registrations);
        model.addAttribute("checkInOpen", event.isCheckInOpen(LocalDateTime.now(clock)));
        model.addAttribute("attendedCount", registrations.stream()
                .filter(r -> r.getStatus() == com.campusevents.domain.RegistrationStatus.ATTENDED).count());
        return "organizer/participants";
    }

    @GetMapping("/events/{id}/participants.csv")
    public ResponseEntity<byte[]> participantsCsv(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me) {
        List<Registration> registrations = registrationService.participants(id, me.getId());
        byte[] body = reportService.participantsCsv(registrations).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"event-" + id + "-participants.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    @PostMapping("/registrations/{registrationId}/check-in")
    public String checkInManually(@PathVariable Long registrationId, @AuthenticationPrincipal AppUserDetails me,
                                  RedirectAttributes redirect) {
        Registration registration = registrationService.checkInById(registrationId, me.getId());
        redirect.addFlashAttribute("success", registration.getUser().getFullName() + " checked in.");
        return "redirect:/organizer/events/" + registration.getEvent().getId() + "/participants";
    }

    /** Opened by scanning an attendee's QR ticket. Shows who it is before confirming. */
    @GetMapping("/checkin/{token}")
    public String checkInPage(@PathVariable String token, @AuthenticationPrincipal AppUserDetails me, Model model) {
        Registration registration = registrationService.findTicket(token, me.getId());
        model.addAttribute("registration", registration);
        model.addAttribute("token", token);
        model.addAttribute("checkInOpen", registration.getEvent().isCheckInOpen(LocalDateTime.now(clock)));
        return "organizer/checkin";
    }

    @PostMapping("/checkin/{token}")
    public String checkIn(@PathVariable String token, @AuthenticationPrincipal AppUserDetails me,
                          RedirectAttributes redirect) {
        Registration registration = registrationService.checkInByToken(token, me.getId());
        redirect.addFlashAttribute("success", "✔ " + registration.getUser().getFullName() + " checked in.");
        return "redirect:/organizer/events/" + registration.getEvent().getId() + "/participants";
    }
}

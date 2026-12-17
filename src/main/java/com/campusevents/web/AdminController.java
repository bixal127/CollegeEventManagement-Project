package com.campusevents.web;

import com.campusevents.domain.Role;
import com.campusevents.dto.VenueForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.security.AppUserDetails;
import com.campusevents.service.EventService;
import com.campusevents.service.ReportService;
import com.campusevents.service.UserService;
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

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final ReportService reportService;
    private final EventService eventService;
    private final UserService userService;
    private final VenueService venueService;

    public AdminController(ReportService reportService, EventService eventService,
                           UserService userService, VenueService venueService) {
        this.reportService = reportService;
        this.eventService = eventService;
        this.userService = userService;
        this.venueService = venueService;
    }

    @GetMapping({"", "/dashboard"})
    public String dashboard(Model model) {
        model.addAttribute("stats", reportService.dashboard());
        return "admin/dashboard";
    }

    @GetMapping("/reports/events.csv")
    public ResponseEntity<byte[]> eventsReport() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"events-report.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(reportService.eventsCsv().getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ approvals

    @GetMapping("/approvals")
    public String approvals(Model model) {
        model.addAttribute("events", eventService.pendingApproval());
        return "admin/approvals";
    }

    @PostMapping("/events/{id}/approve")
    public String approve(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        eventService.approve(id, me.getId());
        redirect.addFlashAttribute("success", "Event approved and published.");
        return "redirect:/admin/approvals";
    }

    @PostMapping("/events/{id}/reject")
    public String reject(@PathVariable Long id, @RequestParam String reason,
                         @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        eventService.reject(id, me.getId(), reason);
        redirect.addFlashAttribute("success", "Event rejected. The organiser has been notified.");
        return "redirect:/admin/approvals";
    }

    // ------------------------------------------------------------------ users

    @GetMapping("/users")
    public String users(Model model) {
        model.addAttribute("users", userService.all());
        model.addAttribute("roles", Role.values());
        return "admin/users";
    }

    @PostMapping("/users/{id}/role")
    public String changeRole(@PathVariable Long id, @RequestParam Role role,
                             @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        userService.changeRole(me.getId(), id, role);
        redirect.addFlashAttribute("success", "Role updated. It applies the next time the user signs in.");
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/enabled")
    public String setEnabled(@PathVariable Long id, @RequestParam boolean enabled,
                             @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        userService.setEnabled(me.getId(), id, enabled);
        redirect.addFlashAttribute("success", enabled ? "Account enabled." : "Account disabled.");
        return "redirect:/admin/users";
    }

    // ------------------------------------------------------------------ venues

    @GetMapping("/venues")
    public String venues(Model model) {
        model.addAttribute("venues", venueService.all());
        return "admin/venues";
    }

    @GetMapping("/venues/new")
    public String newVenue(Model model) {
        model.addAttribute("form", new VenueForm());
        model.addAttribute("venueId", null);
        return "admin/venue-form";
    }

    @PostMapping("/venues/new")
    public String createVenue(@Valid @ModelAttribute("form") VenueForm form, BindingResult result,
                              Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                venueService.create(form);
                redirect.addFlashAttribute("success", "Venue added.");
                return "redirect:/admin/venues";
            } catch (BusinessException ex) {
                model.addAttribute("error", ex.getMessage());
            }
        }
        model.addAttribute("venueId", null);
        return "admin/venue-form";
    }

    @GetMapping("/venues/{id}/edit")
    public String editVenue(@PathVariable Long id, Model model) {
        model.addAttribute("form", VenueForm.from(venueService.get(id)));
        model.addAttribute("venueId", id);
        return "admin/venue-form";
    }

    @PostMapping("/venues/{id}/edit")
    public String updateVenue(@PathVariable Long id, @Valid @ModelAttribute("form") VenueForm form,
                              BindingResult result, Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                venueService.update(id, form);
                redirect.addFlashAttribute("success", "Venue updated.");
                return "redirect:/admin/venues";
            } catch (BusinessException ex) {
                model.addAttribute("error", ex.getMessage());
            }
        }
        model.addAttribute("venueId", id);
        return "admin/venue-form";
    }

    @PostMapping("/venues/{id}/active")
    public String setVenueActive(@PathVariable Long id, @RequestParam boolean active, RedirectAttributes redirect) {
        venueService.setActive(id, active);
        redirect.addFlashAttribute("success", active ? "Venue is bookable again." : "Venue hidden from new bookings.");
        return "redirect:/admin/venues";
    }
}

package com.campusevents.web;

import com.campusevents.domain.Event;
import com.campusevents.security.AppUserDetails;
import com.campusevents.service.EventService;
import com.campusevents.service.NotificationService;
import com.campusevents.service.RegistrationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class HomeController {

    private final EventService eventService;
    private final RegistrationService registrationService;
    private final NotificationService notificationService;

    public HomeController(EventService eventService, RegistrationService registrationService,
                          NotificationService notificationService) {
        this.eventService = eventService;
        this.registrationService = registrationService;
        this.notificationService = notificationService;
    }

    @GetMapping("/home")
    public String home(@AuthenticationPrincipal AppUserDetails me, Model model) {
        List<Event> upcoming = eventService.upcoming();
        model.addAttribute("upcoming", upcoming);
        model.addAttribute("seats", registrationService.seatsTakenByEvent(upcoming.stream().map(Event::getId).toList()));
        model.addAttribute("myRegistrations", registrationService.upcomingForUser(me.getId()));
        model.addAttribute("notifications", notificationService.latestForUser(me.getId()));
        if (me.canOrganize()) {
            model.addAttribute("myEvents", eventService.createdBy(me.getId()).stream().limit(5).toList());
        }
        return "home";
    }
}

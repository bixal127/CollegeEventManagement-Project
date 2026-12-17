package com.campusevents.web;

import com.campusevents.domain.Registration;
import com.campusevents.security.AppUserDetails;
import com.campusevents.service.NotificationService;
import com.campusevents.service.QrCodeService;
import com.campusevents.service.RegistrationService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pages about the logged-in user's own data: registrations, tickets and notifications. */
@Controller
public class MyController {

    private final RegistrationService registrationService;
    private final NotificationService notificationService;
    private final QrCodeService qrCodeService;
    private final Clock clock;

    public MyController(RegistrationService registrationService, NotificationService notificationService,
                        QrCodeService qrCodeService, Clock clock) {
        this.registrationService = registrationService;
        this.notificationService = notificationService;
        this.qrCodeService = qrCodeService;
        this.clock = clock;
    }

    @GetMapping("/my/registrations")
    public String registrations(@AuthenticationPrincipal AppUserDetails me, Model model) {
        List<Registration> registrations = registrationService.forUser(me.getId());
        Map<Long, Long> positions = new HashMap<>();
        registrations.forEach(r -> positions.put(r.getId(), registrationService.waitlistPosition(r)));
        model.addAttribute("registrations", registrations);
        model.addAttribute("positions", positions);
        model.addAttribute("now", LocalDateTime.now(clock));
        return "my/registrations";
    }

    @GetMapping(value = "/my/registrations/{id}/qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    @ResponseBody
    public ResponseEntity<byte[]> qr(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me) {
        Registration ticket = registrationService.ownTicket(id, me.getId());
        byte[] png = qrCodeService.png(qrCodeService.checkInUrl(ticket.getQrToken()), 300);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(png);
    }

    @GetMapping("/notifications")
    public String notifications(@RequestParam(defaultValue = "0") int page,
                                @AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("notifications", notificationService.forUser(me.getId(), Math.max(page, 0)));
        return "my/notifications";
    }

    @PostMapping("/notifications/read-all")
    public String markAllRead(@AuthenticationPrincipal AppUserDetails me) {
        notificationService.markAllRead(me.getId());
        return "redirect:/notifications";
    }
}

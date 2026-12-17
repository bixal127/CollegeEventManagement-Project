package com.campusevents.web;

import com.campusevents.security.AppUserDetails;
import com.campusevents.service.EventService;
import com.campusevents.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Values every page's navbar needs. */
@ControllerAdvice(basePackages = "com.campusevents.web")
public class GlobalModelAttributes {

    private final NotificationService notificationService;
    private final EventService eventService;

    public GlobalModelAttributes(NotificationService notificationService, EventService eventService) {
        this.notificationService = notificationService;
        this.eventService = eventService;
    }

    /** Used by the navbar to highlight the current section. */
    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request.getRequestURI();
    }

    @ModelAttribute("me")
    public AppUserDetails me(@AuthenticationPrincipal AppUserDetails me) {
        return me;
    }

    @ModelAttribute("unreadCount")
    public long unreadCount(@AuthenticationPrincipal AppUserDetails me) {
        return me == null ? 0 : notificationService.unreadCount(me.getId());
    }

    @ModelAttribute("pendingApprovals")
    public long pendingApprovals(@AuthenticationPrincipal AppUserDetails me) {
        return me != null && me.isAdmin() ? eventService.pendingCount() : 0;
    }
}

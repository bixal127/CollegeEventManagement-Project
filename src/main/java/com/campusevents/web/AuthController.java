package com.campusevents.web;

import com.campusevents.dto.SignupForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.security.AppUserDetails;
import com.campusevents.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/")
    public String root(@AuthenticationPrincipal AppUserDetails me) {
        return me == null ? "redirect:/login" : "redirect:/home";
    }

    @GetMapping("/login")
    public String login(@AuthenticationPrincipal AppUserDetails me) {
        return me == null ? "auth/login" : "redirect:/home";
    }

    @GetMapping("/signup")
    public String signupForm(Model model) {
        model.addAttribute("form", new SignupForm());
        return "auth/signup";
    }

    @PostMapping("/signup")
    public String signup(@Valid @ModelAttribute("form") SignupForm form, BindingResult result,
                         Model model, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return "auth/signup";
        }
        try {
            userService.signup(form);
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return "auth/signup";
        }
        redirect.addFlashAttribute("success", "Account created. You can now sign in.");
        return "redirect:/login";
    }
}

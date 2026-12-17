package com.campusevents.service;

import com.campusevents.domain.Role;
import com.campusevents.domain.User;
import com.campusevents.dto.SignupForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.exception.NotFoundException;
import com.campusevents.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Self sign-up always creates a student account; an admin can promote it to faculty. */
    @Transactional
    public User signup(SignupForm form) {
        String email = form.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException("An account with this email already exists");
        }
        User user = new User(form.getFullName().trim(), email, passwordEncoder.encode(form.getPassword()), Role.STUDENT);
        user.setDepartment(blankToNull(form.getDepartment()));
        user.setPhone(blankToNull(form.getPhone()));
        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public List<User> all() {
        return userRepository.findAllByOrderByRoleAscFullNameAsc();
    }

    @Transactional
    public void changeRole(Long adminId, Long userId, Role role) {
        if (adminId.equals(userId)) {
            throw new BusinessException("You can't change your own role");
        }
        User user = get(userId);
        user.setRole(role);
    }

    @Transactional
    public void setEnabled(Long adminId, Long userId, boolean enabled) {
        if (adminId.equals(userId)) {
            throw new BusinessException("You can't disable your own account");
        }
        get(userId).setEnabled(enabled);
    }

    @Transactional(readOnly = true)
    public User get(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}

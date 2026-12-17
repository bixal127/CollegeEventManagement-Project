package com.campusevents.repository;

import com.campusevents.domain.Role;
import com.campusevents.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findAllByEnabledTrue();

    List<User> findAllByRoleAndEnabledTrue(Role role);

    List<User> findAllByOrderByRoleAscFullNameAsc();

    long countByRole(Role role);
}

package com.sakai.backend.admin;

import com.sakai.backend.auth.dto.UserDto;
import com.sakai.backend.user.Role;
import com.sakai.backend.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin: customer list. Role is enforced at the method layer via
 * {@code @PreAuthorize}, not by URL matching alone (see spec 5.9).
 */
@RestController
@RequestMapping("/api/admin/customers")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCustomerController {

    private final UserRepository userRepository;

    public AdminCustomerController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping
    public Page<UserDto> list(Pageable pageable) {
        return userRepository.findByRole(Role.CUSTOMER, pageable).map(UserDto::from);
    }
}

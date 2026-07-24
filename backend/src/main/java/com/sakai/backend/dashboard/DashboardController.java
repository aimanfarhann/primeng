package com.sakai.backend.dashboard;

import com.sakai.backend.user.UserRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Protected dashboard data. Requires a valid JWT (enforced by the security
 * filter chain). The customer count is real (derived from the users table);
 * the remaining figures are representative demo values.
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final UserRepository userRepository;

    public DashboardController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/stats")
    public DashboardStats stats() {
        long customers = userRepository.count();
        return new DashboardStats(
                152,      // orders
                24,       // new orders since last visit
                2100.00,  // revenue
                52.0,     // revenue growth %
                customers,
                520,      // newly registered
                152,      // unread comments
                85);      // responded comments
    }
}

package com.sakai.backend.audit;

import com.sakai.backend.user.User;
import com.sakai.backend.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Records every admin mutation ({@code POST/PUT/PATCH/DELETE} under
 * {@code /api/admin/**}) to the {@link AdminAuditLog} after the request
 * completes. Read requests are ignored. A failed audit write never affects the
 * audited request.
 */
public class AuditInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuditInterceptor.class);
    private static final Set<String> MUTATIONS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final AuditService auditService;
    private final UserRepository userRepository;

    public AuditInterceptor(AuditService auditService, UserRepository userRepository) {
        this.auditService = auditService;
        this.userRepository = userRepository;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (path == null || !path.startsWith("/api/admin/") || !MUTATIONS.contains(method)) {
            return;
        }
        try {
            String email = currentAdminEmail();
            UUID adminId = email == null ? null
                    : userRepository.findByEmail(email).map(User::getId).orElse(null);
            String[] segments = path.split("/");
            // ["", "api", "admin", entityType, entityId, ...]
            String entityType = segments.length > 3 ? segments[3] : null;
            String entityId = segments.length > 4 ? segments[4] : null;
            auditService.record(new AdminAuditLog(adminId, email, method, path, entityType, entityId,
                    response.getStatus(), clientIp(request), null));
        } catch (RuntimeException auditFailure) {
            log.warn("Failed to write admin audit log for {} {}", method, path, auditFailure);
        }
    }

    private String currentAdminEmail() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        return auth.getName();
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}

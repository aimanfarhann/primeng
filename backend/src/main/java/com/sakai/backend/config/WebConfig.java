package com.sakai.backend.config;

import com.sakai.backend.audit.AuditInterceptor;
import com.sakai.backend.audit.AuditService;
import com.sakai.backend.user.UserRepository;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves admin-uploaded product images from the local uploads directory at
 * {@code /uploads/**} (public, read-only) and registers the admin audit
 * interceptor over {@code /api/admin/**}.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final String uploadDir;
    private final AuditService auditService;
    private final UserRepository userRepository;

    public WebConfig(@Value("${app.uploads.dir}") String uploadDir, AuditService auditService,
                     UserRepository userRepository) {
        this.uploadDir = uploadDir;
        this.auditService = auditService;
        this.userRepository = userRepository;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dir = Path.of(uploadDir).toAbsolutePath().normalize();
        String location = dir.toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/uploads/**").addResourceLocations(location);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuditInterceptor(auditService, userRepository))
                .addPathPatterns("/api/admin/**");
    }
}

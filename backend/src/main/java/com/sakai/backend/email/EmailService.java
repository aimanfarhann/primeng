package com.sakai.backend.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/**
 * Sends transactional email. In local dev this goes to MailHog (SMTP :1025),
 * viewable at http://localhost:8025.
 */
@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final String from;

    public EmailService(JavaMailSender mailSender, @Value("${app.mail.from:no-reply@sakai.dev}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public void sendPasswordResetEmail(String to, String resetLink) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("Reset your Sakai Shop password");
        message.setText("""
                We received a request to reset your password.

                Reset it here: %s

                This link expires in 30 minutes. If you did not request this, ignore this email.
                """.formatted(resetLink));
        mailSender.send(message);
    }

    /**
     * Sends a multipart/alternative message (plain-text part + HTML part). Throws
     * on a build error; SMTP transport errors surface to the caller (the outbox
     * drain treats them as retryable).
     */
    public void sendHtml(String to, String subject, String htmlBody, String textBody) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(textBody, htmlBody);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new IllegalStateException("Failed to build email to " + to, e);
        }
    }
}

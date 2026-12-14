package com.knowsphere.support;

import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import com.knowsphere.persistence.SupportRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Sends support e-mails in the background. Failures are logged and recorded, never shown to the visitor. */
@Component
public class SupportMailer {
    private static final Logger log = LoggerFactory.getLogger(SupportMailer.class);
    private final ObjectProvider<JavaMailSender> sender;
    private final AppProperties props;
    private final SupportRepository repo;

    public SupportMailer(ObjectProvider<JavaMailSender> sender, AppProperties props, SupportRepository repo) {
        this.sender = sender;
        this.props = props;
        this.repo = repo;
    }

    @Async("mailExecutor")
    public void send(UUID id, String name, String email, String subject, String body) {
        JavaMailSender mail = sender.getIfAvailable();
        if (!props.support().mailEnabled() || mail == null) return;       // message stays stored with status RECEIVED
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setTo(props.support().email());
            if (props.support().from() != null && !props.support().from().isBlank()) m.setFrom(props.support().from());
            m.setReplyTo(TextAnalysis.singleLine(email));
            m.setSubject("[KnowSphere support] " + TextAnalysis.singleLine(subject));
            m.setText("From: " + TextAnalysis.singleLine(name) + " <" + TextAnalysis.singleLine(email) + ">\n\n" + body);
            mail.send(m);
            repo.updateStatus(id, "EMAILED");
        } catch (Exception e) {
            log.error("Support e-mail {} could not be sent", id, e);
            repo.updateStatus(id, "EMAIL_FAILED");
        }
    }
}

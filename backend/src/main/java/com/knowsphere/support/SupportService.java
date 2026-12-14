package com.knowsphere.support;

import com.knowsphere.common.RateLimiter;
import com.knowsphere.config.AppProperties;
import com.knowsphere.persistence.SupportRepository;
import com.knowsphere.persistence.SupportRepository.SupportRow;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class SupportService {
    private final SupportRepository repo;
    private final SupportMailer mailer;
    private final RateLimiter limiter;
    private final AppProperties props;

    public SupportService(SupportRepository repo, SupportMailer mailer, RateLimiter limiter, AppProperties props) {
        this.repo = repo;
        this.mailer = mailer;
        this.limiter = limiter;
        this.props = props;
    }

    /** Always stores the message first, so nothing is lost even if e-mail delivery is not configured or fails. */
    public void submit(UUID userIdOrNull, String name, String email, String subject, String message, String clientIp) {
        limiter.check("support:" + clientIp, props.rateLimit().supportPerHour(), Duration.ofHours(1));
        UUID id = repo.insert(userIdOrNull, name.strip(), email.strip(), subject.strip(), message.strip());
        mailer.send(id, name.strip(), email.strip(), subject.strip(), message.strip());
    }

    public List<SupportRow> recent() { return repo.recent(100); }
}

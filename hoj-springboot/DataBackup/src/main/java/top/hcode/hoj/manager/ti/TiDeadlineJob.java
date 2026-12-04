package top.hcode.hoj.manager.ti;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class TiDeadlineJob {
    private final TiService service;
    @Scheduled(fixedDelay = 30000, initialDelay = 60000)
    public void closeExpired() {
        for (Long id : service.expiredIds()) {
            try { service.expire(id); } catch (RuntimeException e) { log.warn("Dogti auto-submit failed for attempt {}", id); }
        }
    }
}

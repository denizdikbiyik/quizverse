package com.quizverse.audit.api;

import com.quizverse.audit.app.AuditQueries;
import com.quizverse.chassis.security.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditQueries queries;

    public AuditController(AuditQueries queries) {
        this.queries = queries;
    }

    /** The caller's own activity log (used by the "Geçmişim" screen). */
    @GetMapping("/me/activity")
    public AuditQueries.Page myActivity(@RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return queries.events(new AuditQueries.EventFilter(null, CurrentUser.id(), null, null, null, null, null,
                Math.max(page, 0), Math.min(size, 50)));
    }

    @GetMapping("/admin/events")
    public AuditQueries.Page events(@RequestParam(required = false) String type,
                                    @RequestParam(required = false) String userId,
                                    @RequestParam(required = false) String source,
                                    @RequestParam(required = false) String aggregateId,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "30") int size) {
        return queries.events(new AuditQueries.EventFilter(type, userId, source, aggregateId, q, from, to,
                Math.max(page, 0), Math.min(size, 100)));
    }

    @GetMapping("/admin/event-types")
    public List<String> types() {
        return queries.eventTypes();
    }

    @GetMapping("/admin/errors")
    public AuditQueries.Page errors(@RequestParam(required = false) String service,
                                    @RequestParam(defaultValue = "ERROR") String level,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "30") int size) {
        return queries.errors(service, level, q, from, to, Math.max(page, 0), Math.min(size, 100));
    }

    @GetMapping("/admin/stats/overview")
    public Map<String, Object> overview() {
        return queries.overview();
    }

    @GetMapping("/admin/stats/timeline")
    public List<Map<String, Object>> timeline(@RequestParam(defaultValue = "24") int hours) {
        return queries.timeline(Math.min(Math.max(hours, 1), 168));
    }
}

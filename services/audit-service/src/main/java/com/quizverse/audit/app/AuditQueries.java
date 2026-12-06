package com.quizverse.audit.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.quizverse.audit.es.EsClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Admin read side over the audit log (audit-events-*) and the centralized application logs (logs-*). */
@Service
public class AuditQueries {

    public record EventFilter(String type, String userId, String source, String aggregateId, String q,
                              Instant from, Instant to, int page, int size) { }

    public record Page(List<JsonNode> items, long total, int page, int size, String note) { }

    private final EsClient es;
    private final ObjectMapper mapper;

    public AuditQueries(EsClient es) {
        this.es = es;
        this.mapper = es.mapper();
    }

    public Page events(EventFilter f) {
        ObjectNode bool = mapper.createObjectNode();
        ArrayNode filter = bool.putArray("filter");
        term(filter, "eventType", f.type());
        term(filter, "userId", f.userId());
        term(filter, "source", f.source());
        term(filter, "aggregateId", f.aggregateId());
        range(filter, "occurredAt", f.from(), f.to());
        if (f.q() != null && !f.q().isBlank()) {
            bool.putArray("must").addObject().putObject("simple_query_string").put("query", f.q())
                    .putArray("fields").add("payloadText").add("eventType").add("aggregateId");
        }
        ObjectNode body = mapper.createObjectNode();
        body.putObject("query").set("bool", bool);
        body.putArray("sort").addObject().put("occurredAt", "desc");
        body.put("from", f.page() * f.size()).put("size", f.size());
        body.put("track_total_hits", true);
        return search("audit-events-*", body, f.page(), f.size());
    }

    public List<String> eventTypes() {
        ObjectNode body = mapper.createObjectNode().put("size", 0);
        body.putObject("aggs").putObject("types").putObject("terms").put("field", "eventType").put("size", 100);
        List<String> out = new ArrayList<>();
        try {
            es.request("POST", "/audit-events-*/_search", body.toString())
                    .path("aggregations").path("types").path("buckets").forEach(b -> out.add(b.path("key").asText()));
        } catch (HttpClientErrorException.NotFound ignored) {
            // no events yet
        }
        return out;
    }

    /** ERROR (and optionally WARN) lines of all services, shipped by Fluent Bit (structured ECS JSON logs). */
    public Page errors(String service, String level, String q, Instant from, Instant to, int page, int size) {
        ObjectNode bool = mapper.createObjectNode();
        ArrayNode filter = bool.putArray("filter");
        ArrayNode levels = filter.addObject().putObject("bool").putArray("should");
        for (String l : ("WARN".equalsIgnoreCase(level) ? List.of("ERROR", "WARN") : List.of("ERROR"))) {
            levels.addObject().putObject("match").put("log.level", l);
        }
        if (service != null && !service.isBlank()) {
            filter.addObject().putObject("match_phrase").put("service.name", service);
        }
        range(filter, "@timestamp", from, to);
        if (q != null && !q.isBlank()) {
            bool.putArray("must").addObject().putObject("simple_query_string").put("query", q);
        }
        ObjectNode body = mapper.createObjectNode();
        body.putObject("query").set("bool", bool);
        body.putArray("sort").addObject().put("@timestamp", "desc");
        body.put("from", page * size).put("size", size);
        return search("logs-*", body, page, size);
    }

    public Map<String, Object> overview() {
        ZoneId tr = ZoneId.of("Europe/Istanbul");
        Instant today = LocalDate.now(tr).atStartOfDay(tr).toInstant();
        ObjectNode body = mapper.createObjectNode().put("size", 0);
        body.putObject("query").putObject("range").putObject("occurredAt").put("gte", today.toString());
        ObjectNode aggs = body.putObject("aggs");
        aggs.putObject("types").putObject("terms").put("field", "eventType").put("size", 50);
        ObjectNode rev = aggs.putObject("revenue");
        rev.putObject("filter").putObject("term").put("eventType", "PaymentSucceeded");
        rev.putObject("aggs").putObject("sum").putObject("sum").put("field", "amountCents");
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        try {
            JsonNode res = es.request("POST", "/audit-events-*/_search", body.toString());
            res.path("aggregations").path("types").path("buckets")
                    .forEach(b -> counts.put(b.path("key").asText(), b.path("doc_count").asLong()));
            out.put("revenueTodayCents", res.path("aggregations").path("revenue").path("sum").path("value").asLong(0));
        } catch (HttpClientErrorException.NotFound e) {
            out.put("revenueTodayCents", 0);
        }
        out.put("eventsToday", counts);
        out.put("errorsLast24h", countErrors24h());
        return out;
    }

    /** Hourly event counts for the admin dashboard chart. */
    public List<Map<String, Object>> timeline(int hours) {
        ObjectNode body = mapper.createObjectNode().put("size", 0);
        body.putObject("query").putObject("range").putObject("occurredAt").put("gte", "now-" + hours + "h");
        ObjectNode hist = body.putObject("aggs").putObject("perHour");
        hist.putObject("date_histogram").put("field", "occurredAt").put("fixed_interval", "1h").put("min_doc_count", 0);
        hist.putObject("aggs").putObject("types").putObject("terms").put("field", "eventType").put("size", 10);
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            es.request("POST", "/audit-events-*/_search", body.toString())
                    .path("aggregations").path("perHour").path("buckets").forEach(b -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("time", b.path("key_as_string").asText());
                        row.put("total", b.path("doc_count").asLong());
                        b.path("types").path("buckets").forEach(t -> row.put(t.path("key").asText(), t.path("doc_count").asLong()));
                        out.add(row);
                    });
        } catch (HttpClientErrorException.NotFound ignored) {
            // nothing yet
        }
        return out;
    }

    private long countErrors24h() {
        ObjectNode body = mapper.createObjectNode();
        ObjectNode bool = body.putObject("query").putObject("bool");
        bool.putArray("filter").addObject().putObject("match").put("log.level", "ERROR");
        bool.withArray("filter").addObject().putObject("range").putObject("@timestamp").put("gte", "now-24h");
        try {
            return es.request("POST", "/logs-*/_count", body.toString()).path("count").asLong(0);
        } catch (Exception e) {
            return -1; // log pipeline (obs profile) not running
        }
    }

    private Page search(String index, ObjectNode body, int page, int size) {
        try {
            JsonNode res = es.request("POST", "/" + index + "/_search", body.toString());
            List<JsonNode> items = new ArrayList<>();
            res.path("hits").path("hits").forEach(h -> {
                ObjectNode src = (ObjectNode) h.path("_source");
                src.put("_id", h.path("_id").asText());
                items.add(src);
            });
            return new Page(items, res.path("hits").path("total").path("value").asLong(), page, size, null);
        } catch (HttpClientErrorException.NotFound e) {
            return new Page(List.of(), 0, page, size, "Index " + index + " not found (is the obs profile running?)");
        }
    }

    private static void term(ArrayNode filter, String field, String value) {
        if (value != null && !value.isBlank()) {
            filter.addObject().putObject("term").put(field, value);
        }
    }

    private static void range(ArrayNode filter, String field, Instant from, Instant to) {
        if (from == null && to == null) return;
        ObjectNode r = filter.addObject().putObject("range").putObject(field);
        if (from != null) r.put("gte", from.toString());
        if (to != null) r.put("lte", to.toString());
    }
}

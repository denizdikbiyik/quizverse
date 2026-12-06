package com.quizverse.discovery.es;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Minimal Elasticsearch REST client (JSON in / JSON out) — keeps the service free of client-version coupling. */
@Component
public class EsClient {

    private final RestClient http;
    private final ObjectMapper mapper;

    public EsClient(@Value("${elasticsearch.url}") String url, ObjectMapper mapper) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(10000);
        this.http = RestClient.builder().baseUrl(url).requestFactory(f).build();
        this.mapper = mapper;
    }

    public JsonNode request(String method, String path, Object body) {
        RestClient.RequestBodySpec spec = http.method(org.springframework.http.HttpMethod.valueOf(method)).uri(path)
                .contentType(MediaType.APPLICATION_JSON);
        if (body != null) {
            spec.body(body instanceof String s ? s : mapper.valueToTree(body).toString());
        }
        String res = spec.retrieve().body(String.class);
        try {
            return res == null ? mapper.createObjectNode() : mapper.readTree(res);
        } catch (Exception e) {
            throw new IllegalStateException("Bad ES response", e);
        }
    }

    public boolean exists(String path) {
        try {
            http.head().uri(path).retrieve().toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        }
    }

    /** op_type=create: returns false if the document already exists (used for idempotency). */
    public boolean createIfAbsent(String index, String id, Object doc) {
        try {
            request("PUT", "/" + index + "/_create/" + id, doc);
            return true;
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatusCode.valueOf(409))) {
                return false;
            }
            throw e;
        }
    }

    public ObjectMapper mapper() {
        return mapper;
    }
}

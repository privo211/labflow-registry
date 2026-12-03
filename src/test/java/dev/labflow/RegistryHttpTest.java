package dev.labflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.*;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class RegistryHttpTest {
    @LocalServerPort int port;
    final HttpClient client = HttpClient.newHttpClient();

    @Test
    void recordsOrderedHistoryAndRejectsStaleOrInvalidUpdates() throws Exception {
        var created = post("/api/samples", row("lab-001", "demo-01"));
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(created.headers().firstValue("Location")).contains("/api/samples/LAB-001");
        assertThat(post("/api/samples", row("LAB-001", "DEMO-01")).statusCode()).isEqualTo(409);
        assertThat(post("/api/samples/LAB-001/transitions", change("APPROVED", 0)).statusCode()).isEqualTo(409);
        assertThat(post("/api/samples/LAB-001/transitions", change("IN_REVIEW", 0)).statusCode()).isEqualTo(200);
        assertThat(post("/api/samples/LAB-001/transitions", change("REJECTED", 0)).statusCode()).isEqualTo(409);
        assertThat(post("/api/samples/LAB-001/transitions", change("APPROVED", 1)).statusCode()).isEqualTo(200);
        var history = get("/api/samples/lab-001/events");
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<java.util.List<String>>read(history.body(), "$[*].toStatus"))
            .containsExactly("RECEIVED", "IN_REVIEW", "APPROVED");
        assertThat(JsonPath.<java.util.List<Integer>>read(history.body(), "$[*].version"))
            .containsExactly(0, 1, 2);
    }

    @Test
    void importsAreRepeatableAndMixedConflictsLeaveNoPartialRecords() throws Exception {
        String batch = batch(row("IMPORT-1", "DEMO-01"), row("IMPORT-2", "DEMO-02"));
        var first = post("/api/imports/samples", batch);
        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(first.body(), "$.created")).isEqualTo(2);
        var repeated = post("/api/imports/samples", batch);
        assertThat(JsonPath.<Integer>read(repeated.body(), "$.created")).isZero();
        assertThat(JsonPath.<Integer>read(repeated.body(), "$.unchanged")).isEqualTo(2);
        assertThat(post("/api/imports/samples", batch(row("IMPORT-3", "OK"),
            row("IMPORT-1", "OTHER"))).statusCode()).isEqualTo(409);
        assertThat(get("/api/samples/IMPORT-3").statusCode()).isEqualTo(404);
        assertThat(JsonPath.<Integer>read(get("/api/samples/IMPORT-1/events").body(), "$.length()"))
            .isEqualTo(1);
    }

    @Test
    void validatesInputAndSupportsReports() throws Exception {
        assertThat(post("/api/samples", row("bad code", "DEMO")).statusCode()).isEqualTo(400);
        assertThat(post("/api/imports/samples", batch(row("DUP-1", "DEMO"),
            row("dup-1", "DEMO"))).statusCode()).isEqualTo(400);
        assertThat(get("/api/samples?size=101").statusCode()).isEqualTo(400);
        assertThat(post("/api/samples", row("REPORT-1", "DEMO")).statusCode()).isEqualTo(201);
        var page = get("/api/samples?status=RECEIVED&size=1");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(page.body(), "$.items.length()")).isEqualTo(1);
        var report = get("/api/reports/status");
        assertThat(report.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Map<String, Integer>>read(report.body(), "$"))
            .containsKeys("RECEIVED", "IN_REVIEW", "APPROVED", "REJECTED");
    }

    @Test
    void concurrentWritersCannotAppendTwoEventsForTheSameVersion() throws Exception {
        assertThat(post("/api/samples", row("RACE-1", "DEMO")).statusCode()).isEqualTo(201);
        assertThat(post("/api/samples/RACE-1/transitions", change("IN_REVIEW", 0)).statusCode()).isEqualTo(200);
        var one = client.sendAsync(request("/api/samples/RACE-1/transitions", change("APPROVED", 1)),
            HttpResponse.BodyHandlers.ofString());
        var two = client.sendAsync(request("/api/samples/RACE-1/transitions", change("REJECTED", 1)),
            HttpResponse.BodyHandlers.ofString());
        CompletableFuture.allOf(one, two).join();
        assertThat(java.util.List.of(one.join().statusCode(), two.join().statusCode()))
            .containsExactlyInAnyOrder(200, 409);
        assertThat(JsonPath.<Integer>read(get("/api/samples/RACE-1/events").body(), "$.length()"))
            .isEqualTo(3);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    private HttpResponse<String> post(String path, String body) throws Exception {
        return client.send(request(path, body), HttpResponse.BodyHandlers.ofString());
    }
    private HttpRequest request(String path, String body) {
        return HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build();
    }
    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
    private static String row(String sample, String lot) {
        return "{\"sampleCode\":\"%s\",\"lotCode\":\"%s\"}".formatted(sample, lot);
    }
    private static String batch(String... rows) { return "{\"samples\":[" + String.join(",", rows) + "]}"; }
    private static String change(String status, int version) {
        return "{\"status\":\"%s\",\"expectedVersion\":%d,\"reason\":\"Demo review decision\"}"
            .formatted(status, version);
    }
}

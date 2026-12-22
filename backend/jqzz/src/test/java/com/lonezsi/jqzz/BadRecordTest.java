package com.lonezsi.jqzz;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import com.jayway.jsonpath.JsonPath;
import com.lonezsi.jqzz.model.GameRecord;
import com.lonezsi.jqzz.model.PlayerResult;
import com.lonezsi.jqzz.repository.GameRecordRepository;

/** One game record with unreadable content must not break the profile or the history. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BadRecordTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private GameRecordRepository records;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void brokenContentStillGivesProfileAndHistory() throws Exception {
        String u = JsonPath.read(send("POST", "/users/register", null, "{\"name\": \"Ann\"}").body(), "$.id");
        GameRecord r = new GameRecord();
        r.setCode("BAD1");
        r.setQuizName("Broken");
        r.setHostId(u);
        r.setFinishedAt(LocalDateTime.now());
        r.setPlayers(List.of(new PlayerResult(u, "Ann", 7, 1)));
        r.setContent("{not json");
        long id = records.save(r).getId();

        HttpResponse<String> profile = send("GET", "/profile/" + u, u, null);
        assertThat(profile.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(profile.body(), "$.stats.games")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(profile.body(), "$.stats.points")).isEqualTo(7);
        assertThat(JsonPath.<List<Object>>read(profile.body(), "$.stats.byType")).isEmpty();

        HttpResponse<String> history = send("GET", "/history/" + id, u, null);
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Map<String, Object>>read(history.body(), "$.content")).isEmpty();
        assertThat(JsonPath.<String>read(history.body(), "$.quizName")).isEqualTo("Broken");
    }

    private HttpResponse<String> send(String method, String path, String userId, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/json")
            .method(method, json == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json));
        if (userId != null) request.header("X-User-Id", userId);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

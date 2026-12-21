package com.lonezsi.jqzz;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import com.jayway.jsonpath.JsonPath;

/** User names are trimmed, never blank, at most 40 characters, on every way in. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = { "jqzz.auth.enforce-login-key=true", "jqzz.cookie.secure=true", "jqzz.cookie.path=/jqzz/" })
class UserNamesTest {

    @Value("${local.server.port}")
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private static String json(String name) {
        return "{\"name\": \"" + name + "\"}";
    }

    @Test
    void registerChecksTheName() throws Exception {
        assertThat(send("POST", "/users/register", null, json("x".repeat(300))).statusCode()).isEqualTo(400);
        assertThat(send("POST", "/users/register", null, json("   ")).statusCode()).isEqualTo(400);
        assertThat(send("POST", "/users/register", null, "{}").statusCode()).isEqualTo(400);
        assertThat(send("POST", "/users/register", null, json("x".repeat(40))).statusCode()).isEqualTo(200);
        assertThat(send("POST", "/users/register", null, json("Alice")).statusCode()).isEqualTo(200);
    }

    @Test
    void renamingChecksTheName() throws Exception {
        String me = send("POST", "/users/register", null, json("Alice")).body();
        String id = JsonPath.read(me, "$.id");
        String key = JsonPath.read(me, "$.loginKey");
        for (String path : new String[] { "/users/" + id + "/name", "/users/" + id + "/update" }) {
            assertThat(send("POST", path, key, json("x".repeat(300))).statusCode()).isEqualTo(400);
            assertThat(send("POST", path, key, json("  ")).statusCode()).isEqualTo(400);
            HttpResponse<String> ok = send("POST", path, key, json("  Bob "));
            assertThat(ok.statusCode()).isEqualTo(200);
            assertThat((String) JsonPath.read(ok.body(), "$.name")).isEqualTo("Bob");
        }
        assertThat(send("POST", "/users/" + id + "/name", key, "{}").statusCode()).isEqualTo(400);
        assertThat(send("POST", "/users/" + id + "/update", key, "{\"email\": \"a@b.c\"}").statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> send(String method, String path, String key, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json));
        if (key != null) request.header("X-Login-Key", key);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

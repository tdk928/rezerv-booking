package bg.rezerv.booking.web;

import static org.assertj.core.api.Assertions.assertThat;

import bg.rezerv.booking.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * HTTP договорът на booking. Business е заменен със стабилен отговор,
 * за да се заключи резултатът на слотовете, не имплементацията на клиента.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class BookingHttpCharacterizationTest {

    private static final HttpServer BUSINESS = startBusinessStub();

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private ObjectMapper json;

    @DynamicPropertySource
    static void business(DynamicPropertyRegistry registry) {
        String base = "http://127.0.0.1:" + BUSINESS.getAddress().getPort();
        registry.add("rezerv.business.base-url", () -> base);
        registry.add("rezerv.cas.base-url", () -> base);
    }

    @Test
    void mondayMorningServiceReturnsFourThirtyMinuteSlots() throws Exception {
        JsonNode days = get(
                "/bookings/public/salons/1/slots?serviceId=9&from=2026-12-07&to=2026-12-07",
                HttpStatus.OK);

        assertThat(days).hasSize(1);
        assertThat(days.get(0).get("date").asText()).isEqualTo("2026-12-07");
        JsonNode slots = days.get(0).get("slots");
        assertThat(slots).hasSize(4);
        assertThat(slots.get(0).get("startsAt").asText()).isEqualTo("2026-12-07T07:00:00Z");
        assertThat(slots.get(0).get("endsAt").asText()).isEqualTo("2026-12-07T07:30:00Z");
        assertThat(slots.get(0).get("staff").get(0).get("displayName").asText()).isEqualTo("Ана");
        assertThat(slots.get(3).get("startsAt").asText()).isEqualTo("2026-12-07T08:30:00Z");
    }

    @Test
    void clientWithNoAppointmentsGetsAnEmptySchedule() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-User-Id", "9");
        headers.add("X-User-Roles", "CLIENT");
        ResponseEntity<String> response = http.exchange(
                "/bookings/schedule", HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = json.readTree(response.getBody());
        assertThat(body.get("view").asText()).isEqualTo("CLIENT");
        assertThat(body.get("salons")).isEmpty();
    }

    @Test
    void scheduleWithoutUserIsUnauthorized() throws Exception {
        JsonNode error = get("/bookings/schedule", HttpStatus.UNAUTHORIZED);
        assertThat(error.get("status").asInt()).isEqualTo(401);
        assertThat(error.get("code").asText()).isEqualTo("UNAUTHORIZED");
    }

    private JsonNode get(String path, HttpStatus expected) throws Exception {
        ResponseEntity<String> response = http.getForEntity(path, String.class);
        assertThat(response.getStatusCode()).isEqualTo(expected);
        return json.readTree(response.getBody());
    }

    private static HttpServer startBusinessStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal", exchange -> {
                String path = exchange.getRequestURI().getPath();
                String body = path.contains("availability-context") ? AVAILABILITY : SCOPE;
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private static final String AVAILABILITY = """
            {
              "salonId": 1,
              "timezone": "Europe/Sofia",
              "salonWorkingHours": [
                {"dayOfWeek": 1, "openTime": "09:00:00", "closeTime": "11:00:00"}
              ],
              "closures": [],
              "staff": [
                {
                  "id": 5,
                  "displayName": "Ана",
                  "serviceIds": [9],
                  "workingHours": [],
                  "timeOff": []
                }
              ],
              "services": [
                {"id": 9, "name": "Масаж", "durationMin": 30, "price": 70.00, "active": true}
              ]
            }
            """;

    private static final String SCOPE = """
            {"ownedSalons": [], "staffMemberships": []}
            """;
}

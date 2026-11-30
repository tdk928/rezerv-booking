package bg.rezerv.booking.web;

import static org.assertj.core.api.Assertions.assertThat;

import bg.rezerv.booking.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Запазване на час срещу PostgreSQL и Redis, после същият ред през графика.
 * Business и CAS са локален stub, за да се тества booking, не съседите.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BookingFlowIntegrationTest {

    private static final String STARTS_AT = "2026-12-07T07:00:00Z";
    private static final String ENDS_AT = "2026-12-07T07:30:00Z";
    private static final String BOOKING = """
            {"salonId":1,"serviceId":9,"staffId":5,"startsAt":"%s","clientNote":"проверка"}
            """.formatted(STARTS_AT);

    private static final HttpServer DOWNSTREAM = startDownstream();

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private ObjectMapper json;

    @DynamicPropertySource
    static void downstream(DynamicPropertyRegistry registry) {
        String base = "http://127.0.0.1:" + DOWNSTREAM.getAddress().getPort();
        registry.add("rezerv.business.base-url", () -> base);
        registry.add("rezerv.cas.base-url", () -> base);
    }

    @Test
    @Order(1)
    void bookingWritesTheRowAndTheSameSlotCannotBeTakenAgain() throws Exception {
        JsonNode created = exchange(
                HttpMethod.POST, "/bookings/appointments", BOOKING, headers("42", "CLIENT"), HttpStatus.OK);

        assertThat(created.get("salonId").asLong()).isEqualTo(1);
        assertThat(created.get("staffId").asLong()).isEqualTo(5);
        assertThat(created.get("serviceId").asLong()).isEqualTo(9);
        assertThat(created.get("clientUserId").asLong()).isEqualTo(42);
        assertThat(created.get("startsAt").asText()).isEqualTo(STARTS_AT);
        assertThat(created.get("endsAt").asText()).isEqualTo(ENDS_AT);
        assertThat(created.get("status").asText()).isEqualTo("BOOKED");
        assertThat(created.get("priceSnapshot").decimalValue()).isEqualByComparingTo(new BigDecimal("70.00"));
        assertThat(created.get("clientNote").asText()).isEqualTo("проверка");

        JsonNode days = exchange(
                HttpMethod.GET,
                "/bookings/public/salons/1/slots?serviceId=9&from=2026-12-07&to=2026-12-07",
                null,
                new HttpHeaders(),
                HttpStatus.OK);
        assertThat(days).hasSize(1);
        assertThat(days.get(0).get("slots")).hasSize(3);
        assertThat(days.get(0).get("slots")).noneMatch(slot -> STARTS_AT.equals(slot.get("startsAt").asText()));

        JsonNode conflict = exchange(
                HttpMethod.POST, "/bookings/appointments", BOOKING, headers("42", "CLIENT"), HttpStatus.CONFLICT);
        assertThat(conflict.get("code").asText()).isEqualTo("SLOT_UNAVAILABLE");
    }

    @Test
    @Order(2)
    void scheduleShowsTheBookedHourOnlyToThePeopleWhoShouldSeeIt() throws Exception {
        JsonNode client = schedule("42", "CLIENT");
        assertThat(client.get("view").asText()).isEqualTo("CLIENT");
        assertThat(client.get("salons")).hasSize(1);
        JsonNode hour = onlyUpcoming(client, 1);
        assertThat(hour.get("startsAt").asText()).isEqualTo(STARTS_AT);
        assertThat(hour.get("status").asText()).isEqualTo("BOOKED");
        assertThat(hour.get("serviceName").asText()).isEqualTo("Масаж");
        assertThat(hour.get("staffName").asText()).isEqualTo("Ана");
        assertThat(hour.get("clientName").asText()).isEqualTo("Ана Клиент");
        assertThat(hour.get("clientUserId").asLong()).isEqualTo(42);
        assertThat(client.get("salons").get(0).get("salonName").asText()).isEqualTo("Barber Bros");
        assertThat(client.get("salons").get(0).get("past")).isEmpty();

        JsonNode otherClient = schedule("99", "CLIENT");
        assertThat(otherClient.get("view").asText()).isEqualTo("CLIENT");
        assertThat(otherClient.get("salons")).isEmpty();

        JsonNode staff = schedule("8", "STAFF");
        assertThat(staff.get("view").asText()).isEqualTo("STAFF");
        assertThat(onlyUpcoming(staff, 1).get("clientUserId").asLong()).isEqualTo(42);

        JsonNode otherStaff = schedule("7", "STAFF");
        assertThat(otherStaff.get("view").asText()).isEqualTo("STAFF");
        assertThat(otherStaff.get("salons").get(0).get("upcoming")).isEmpty();
        assertThat(otherStaff.get("salons").get(0).get("past")).isEmpty();

        JsonNode owner = schedule("5", "BUSINESS_OWNER");
        assertThat(owner.get("view").asText()).isEqualTo("OWNER");
        assertThat(onlyUpcoming(owner, 1).get("staffName").asText()).isEqualTo("Ана");

        JsonNode otherOwner = schedule("6", "BUSINESS_OWNER");
        assertThat(otherOwner.get("view").asText()).isEqualTo("OWNER");
        assertThat(otherOwner.get("salons")).hasSize(1);
        assertThat(otherOwner.get("salons").get(0).get("salonId").asLong()).isEqualTo(2);
        assertThat(otherOwner.get("salons").get(0).get("upcoming")).isEmpty();
    }

    private JsonNode schedule(String userId, String roles) throws Exception {
        return exchange(HttpMethod.GET, "/bookings/schedule", null, headers(userId, roles), HttpStatus.OK);
    }

    private JsonNode onlyUpcoming(JsonNode schedule, long salonId) {
        JsonNode salon = null;
        for (JsonNode candidate : schedule.get("salons")) {
            if (candidate.get("salonId").asLong() == salonId) {
                salon = candidate;
            }
        }
        assertThat(salon).isNotNull();
        assertThat(salon.get("upcoming")).hasSize(1);
        return salon.get("upcoming").get(0);
    }

    private JsonNode exchange(HttpMethod method, String path, String body, HttpHeaders headers, HttpStatus expected)
            throws Exception {
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        ResponseEntity<String> response = http.exchange(path, method, new HttpEntity<>(body, headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(expected);
        return json.readTree(response.getBody());
    }

    private static HttpHeaders headers(String userId, String roles) {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-User-Id", userId);
        headers.add("X-User-Roles", roles);
        return headers;
    }

    private static HttpServer startDownstream() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal", BookingFlowIntegrationTest::respond);
            server.start();
            return server;
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private static void respond(HttpExchange exchange) throws IOException {
        exchange.getRequestBody().readAllBytes();
        String path = exchange.getRequestURI().getPath();
        String query = exchange.getRequestURI().getQuery();
        String body = switch (path) {
            case String p when p.contains("availability-context") -> AVAILABILITY;
            case String p when p.contains("/schedule/scope") -> scope(userId(query));
            case String p when p.contains("/schedule/labels") -> LABELS;
            case String p when p.contains("/users/lookup") -> USERS;
            default -> null;
        };
        if (body == null) {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
            return;
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String userId(String query) {
        if (query == null) {
            return "";
        }
        for (String part : query.split("&")) {
            if (part.startsWith("userId=")) {
                return part.substring("userId=".length());
            }
        }
        return "";
    }

    private static String scope(String userId) {
        return switch (userId) {
            case "8" -> STAFF_ON_THE_HOUR;
            case "7" -> OTHER_STAFF;
            case "5" -> OWNER_OF_SALON;
            case "6" -> OWNER_OF_OTHER_SALON;
            default -> EMPTY_SCOPE;
        };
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

    private static final String EMPTY_SCOPE = """
            {"ownedSalons": [], "staffMemberships": []}
            """;

    private static final String STAFF_ON_THE_HOUR = """
            {"ownedSalons": [], "staffMemberships": [
              {"staffId": 5, "salonId": 1, "salonName": "Barber Bros", "displayName": "Ана"}
            ]}
            """;

    private static final String OTHER_STAFF = """
            {"ownedSalons": [], "staffMemberships": [
              {"staffId": 99, "salonId": 1, "salonName": "Barber Bros", "displayName": "Борис"}
            ]}
            """;

    private static final String OWNER_OF_SALON = """
            {"ownedSalons": [
              {"id": 1, "name": "Barber Bros", "cityName": "София", "companyName": "Demo"}
            ], "staffMemberships": []}
            """;

    private static final String OWNER_OF_OTHER_SALON = """
            {"ownedSalons": [
              {"id": 2, "name": "Друг салон", "cityName": "Пловдив", "companyName": "Друга"}
            ], "staffMemberships": []}
            """;

    private static final String LABELS = """
            {
              "salons": [{"id": 1, "name": "Barber Bros", "cityName": "София"}],
              "services": [{"id": 9, "name": "Масаж"}],
              "staff": [{"id": 5, "name": "Ана"}]
            }
            """;

    private static final String USERS = """
            [{"id": 42, "email": "ana@example.bg", "firstName": "Ана", "lastName": "Клиент"}]
            """;
}

package bg.rezerv.booking.client;

import java.util.Collection;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Имена на клиенти. При грешка графикът пак се връща, без име. */
@Component
public class CasClient {

    private static final Logger log = LoggerFactory.getLogger(CasClient.class);
    private static final ParameterizedTypeReference<List<UserSummary>> USER_LIST =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public CasClient(RestClient casRestClient) {
        this.restClient = casRestClient;
    }

    public List<UserSummary> lookupUsers(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        try {
            List<UserSummary> users = restClient.post()
                    .uri("/internal/users/lookup")
                    .body(new LookupBody(List.copyOf(userIds)))
                    .retrieve()
                    .body(USER_LIST);
            return users == null ? List.of() : users;
        } catch (RestClientException ex) {
            log.warn("CAS lookup failed for {} ids", userIds.size(), ex);
            return List.of();
        }
    }

    public record UserSummary(Long id, String email, String firstName, String lastName) {
    }

    private record LookupBody(List<Long> ids) {
    }
}

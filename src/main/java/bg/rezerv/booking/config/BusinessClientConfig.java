package bg.rezerv.booking.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class BusinessClientConfig {

    @Bean
    RestClient businessRestClient(BookingProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.business().baseUrl())
                .build();
    }
}

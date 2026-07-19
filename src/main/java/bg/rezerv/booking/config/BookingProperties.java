package bg.rezerv.booking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "rezerv")
public record BookingProperties(Business business, String timezone) {

    public record Business(String baseUrl) {
    }
}

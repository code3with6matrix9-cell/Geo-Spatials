package com.remosens.geospatials.config.v2;

import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Configuration
@Validated
@ConfigurationProperties(prefix = "app.email.v2")
public class EmailConfig {

    private boolean enabled = false;

    private String host = "smtp.gmail.com";

    private int port = 587;

    private String username;

    private String password;

    private String fromAddress;

    private String fromName = "GeoSPATIALS";

    private int connectionTimeout = 5000;

    private int readTimeout = 5000;

    private int writeTimeout = 5000;

    @AssertTrue(message = "Gmail SMTP host must be smtp.gmail.com")
    public boolean isHostValid() {
        return !enabled
                || "smtp.gmail.com".equalsIgnoreCase(
                host == null ? "" : host.trim()
        );
    }

    @AssertTrue(message = "Gmail SMTP must use port 587")
    public boolean isPortValid() {
        return !enabled || port == 587;
    }

    @AssertTrue(message = "Valid sender email address is required")
    public boolean isFromAddressValid() {
        return !enabled || (
                fromAddress != null
                        && fromAddress.matches(
                        "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$"
                )
        );
    }

    @AssertTrue(message = "SMTP username and App Password are required")
    public boolean isCredentialsValid() {
        return !enabled || (
                username != null && !username.isBlank()
                        && password != null && !password.isBlank()
        );
    }

    @AssertTrue(message = "SMTP timeouts must be between 1 and 30000 milliseconds")
    public boolean isTimeoutsValid() {

        return !enabled || (
                connectionTimeout >= 1
                        && connectionTimeout <= 30000
                        && readTimeout >= 1
                        && readTimeout <= 30000
                        && writeTimeout >= 1
                        && writeTimeout <= 30000
        );
    }

    @AssertTrue(message = "Sender name must be valid")
    public boolean isFromNameValid() {

        return !enabled || (
                fromName != null
                        && !fromName.isBlank()
                        && fromName.chars().noneMatch(Character::isISOControl)
        );
    }
}

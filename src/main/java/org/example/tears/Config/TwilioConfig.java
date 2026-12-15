package org.example.tears.Config;

import com.twilio.Twilio;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * Twilio Verify client. Enabled by default (production / Railway / local behave as before);
 * only the "test" profile sets twilio.enabled=false so the context loads without Twilio credentials.
 */
@Configuration
@ConditionalOnProperty(prefix = "twilio", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TwilioConfig {
    @Value("${twilio.account.sid}")
    private String accountSid;

    @Value("${twilio.auth.token}")
    private String authToken;

    @Value("${twilio.service.sid}")
    private String serviceSid;

    public String getServiceSid() {
        return serviceSid;
    }

    @PostConstruct
    public void initTwilio() {
        Twilio.init(accountSid, authToken);
        System.out.println("✅ Twilio initialized successfully");
    }
}
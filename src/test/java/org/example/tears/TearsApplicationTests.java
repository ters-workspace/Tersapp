package org.example.tears;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Loads the full application context with the "test" profile
 * (src/test/resources/application-test.properties): in-memory H2, test-only values,
 * Twilio and Firebase not initialised. No production secret or database is needed.
 */
@SpringBootTest
@ActiveProfiles("test")
class TearsApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertNotNull(context);
        // The Twilio client is switched off in the test profile (twilio.enabled=false).
        assertFalse(context.containsBean("twilioConfig"));
    }
}

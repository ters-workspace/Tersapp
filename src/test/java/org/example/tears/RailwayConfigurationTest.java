package org.example.tears;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loads application.properties the way Spring does (no application context, no database)
 * with fake environment values, and checks the Railway deployment settings.
 * No real secret is read or printed: assertions only compare against the fake values below.
 */
class RailwayConfigurationTest {

    /** Keys whose value must come from an environment variable, never a literal in Git. */
    private static final Set<String> SECRET_KEYS = Set.of(
            "spring.datasource.url", "spring.datasource.username", "spring.datasource.password",
            "jwt.secret",
            "moyasar.secret-key", "moyasar.webhook.token",
            "twilio.account.sid", "twilio.auth.token", "twilio.service.sid",
            "openai.api-key");

    private Properties raw;

    @BeforeEach
    void loadRaw() throws IOException {
        raw = new Properties();
        try (var in = new ClassPathResource("application.properties").getInputStream()) {
            raw.load(in);
        }
    }

    private static StandardEnvironment environment(MockPropertySource env) throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        MutablePropertySources sources = environment.getPropertySources();
        sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        sources.addFirst(env);
        for (PropertySource<?> ps : new PropertiesPropertySourceLoader()
                .load("application.properties", new ClassPathResource("application.properties"))) {
            sources.addLast(ps);
        }
        return environment;
    }

    private static MockPropertySource fakeRailwayEnv() {
        return new MockPropertySource("fakeEnv")
                .withProperty("DB_URL", "jdbc:mysql://db.example:3306/tears")
                .withProperty("DB_USER", "fake-user")
                .withProperty("DB_PASSWORD", "fake-password")
                .withProperty("JWT_SECRET", "fake-jwt")
                .withProperty("MOYASAR_SECRET_KEY", "fake-moyasar")
                .withProperty("MOYASAR_WEBHOOK_TOKEN", "fake-hook")
                .withProperty("TWILIO_SID", "fake-sid")
                .withProperty("TWILIO_TOKEN", "fake-token")
                .withProperty("TWILIO_SERVICE_SID", "fake-service")
                .withProperty("OPENAI_API_KEY", "fake-openai");
    }

    @Test
    void secretsAreOnlyEnvironmentPlaceholders() {
        for (String key : SECRET_KEYS) {
            String value = raw.getProperty(key);
            assertNotNull(value, key + " must be defined");
            assertTrue(value.matches("\\$\\{[A-Z0-9_]+}"),
                    key + " must be a bare ${ENV_VAR} placeholder without a literal or default value");
        }
        for (String name : raw.stringPropertyNames()) {
            assertFalse(name.matches("[A-Z0-9_]+"),
                    "upper-case key " + name + " looks like an environment variable written into the file");
            String value = raw.getProperty(name);
            assertFalse(value.contains("sk_live_") || value.contains("sk_test_"),
                    name + " contains a Moyasar key literal");
            assertFalse(value.contains("localhost") || value.contains("127.0.0.1"),
                    name + " must not point at a local host");
        }
    }

    @Test
    void railwayValuesResolveFromTheEnvironment() throws IOException {
        StandardEnvironment env = environment(fakeRailwayEnv());

        assertEquals("8080", env.getProperty("server.port"));
        assertEquals("0.0.0.0", env.getProperty("server.address"));
        assertEquals("https://tersapp-production.up.railway.app", env.getProperty("app.base-url"));
        assertEquals("framework", env.getProperty("server.forward-headers-strategy"));

        assertEquals("jdbc:mysql://db.example:3306/tears", env.getProperty("spring.datasource.url"));
        assertEquals("fake-user", env.getProperty("spring.datasource.username"));
        assertEquals("fake-password", env.getProperty("spring.datasource.password"));
        assertEquals("com.mysql.cj.jdbc.Driver", env.getProperty("spring.datasource.driver-class-name"));
        assertEquals("org.hibernate.dialect.MySQLDialect",
                env.getProperty("spring.jpa.properties.hibernate.dialect"));
        assertEquals("Asia/Riyadh", env.getProperty("spring.jpa.properties.hibernate.jdbc.time_zone"));
        assertEquals("Asia/Riyadh", env.getProperty("spring.jackson.time-zone"));

        assertEquals("fake-jwt", env.getProperty("jwt.secret"));
        assertEquals(900000L, env.getProperty("jwt.access-expiration", Long.class));
        assertEquals(2592000000L, env.getProperty("jwt.refresh-expiration", Long.class));

        assertEquals("fake-moyasar", env.getProperty("moyasar.secret-key"));
        assertEquals("fake-hook", env.getProperty("moyasar.webhook.token"));
        assertEquals("https://tersapp-production.up.railway.app/api/v1/tears/payment/success",
                env.getProperty("moyasar.callback-url"));
        assertEquals("https://tersapp-production.up.railway.app/api/v1/tears/payment/success",
                env.getProperty("moyasar.success-url"));
        assertEquals("https://tersapp-production.up.railway.app/api/payment/cancel",
                env.getProperty("moyasar.back-url"));

        assertEquals("fake-sid", env.getProperty("twilio.account.sid"));
        assertEquals("fake-token", env.getProperty("twilio.auth.token"));
        assertEquals("fake-service", env.getProperty("twilio.service.sid"));

        assertEquals("python/ocr.py", env.getProperty("ocr.script.path"));
        assertEquals("ara+eng", env.getProperty("tesseract.language"));
        assertEquals("/app/tessdata", env.getProperty("tesseract.datapath"));
        assertEquals("", env.getProperty("ocr.api-url"), "OCR_API_URL is optional");
        assertEquals("fake-openai", env.getProperty("openai.api-key"));
        assertEquals("gpt-5.6-luna", env.getProperty("openai.model"));
        assertEquals("https://api.openai.com/v1/responses", env.getProperty("openai.url"));

        assertEquals("10MB", env.getProperty("spring.servlet.multipart.max-file-size"));
        assertEquals("60MB", env.getProperty("spring.servlet.multipart.max-request-size"));
        assertEquals("private-uploads", env.getProperty("tears.private-storage.dir"));
        assertEquals("true", env.getProperty("springdoc.api-docs.enabled"));
        assertEquals("true", env.getProperty("springdoc.swagger-ui.enabled"));
    }

    @Test
    void environmentOverridesDefaults() throws IOException {
        StandardEnvironment env = environment(fakeRailwayEnv()
                .withProperty("PORT", "3000")
                .withProperty("APP_BASE_URL", "https://staging.example")
                .withProperty("OCR_API_URL", "https://ocr.example/extract-istimara")
                .withProperty("OPENAI_MODEL", "other-model")
                .withProperty("JPA_DDL_AUTO", "none")
                .withProperty("JPA_GENERATE_DDL", "false"));

        assertEquals("3000", env.getProperty("server.port"));
        assertEquals("https://staging.example/api/v1/tears/payment/success", env.getProperty("moyasar.callback-url"));
        assertEquals("https://staging.example/api/payment/cancel", env.getProperty("moyasar.back-url"));
        assertEquals("https://ocr.example/extract-istimara", env.getProperty("ocr.api-url"));
        assertEquals("other-model", env.getProperty("openai.model"));
        assertEquals("none", env.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("false", env.getProperty("spring.jpa.generate-ddl"));
    }

    @Test
    void missingRequiredSecretFailsInsteadOfUsingAFallback() throws IOException {
        StandardEnvironment env = environment(new MockPropertySource("empty"));
        assertThrows(IllegalArgumentException.class, () -> env.getProperty("jwt.secret"));
        assertThrows(IllegalArgumentException.class, () -> env.getProperty("spring.datasource.password"));
        assertThrows(IllegalArgumentException.class, () -> env.getProperty("moyasar.secret-key"));
    }

    @Test
    void serverDefaultsAreSafe() throws IOException {
        StandardEnvironment env = environment(fakeRailwayEnv());
        String ddl = env.getProperty("spring.jpa.hibernate.ddl-auto");
        assertEquals("update", ddl, "default schema mode must stay as it was");
        assertFalse(ddl.startsWith("create"), "create / create-drop are forbidden");
        assertEquals("false", env.getProperty("spring.jpa.show-sql"));
        assertEquals("never", env.getProperty("server.error.include-message"));
        assertEquals("never", env.getProperty("server.error.include-stacktrace"));
    }

    @Test
    void noPropertyIsDefinedTwiceInTheMainFile() throws IOException {
        List<String> keys = new ArrayList<>();
        try (var in = new ClassPathResource("application.properties").getInputStream()) {
            for (String line : new String(in.readAllBytes()).split("\\R")) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#") || t.startsWith("!")) continue;
                int eq = t.indexOf('=');
                keys.add((eq < 0 ? t : t.substring(0, eq)).trim());
            }
        }
        Set<String> seen = new TreeSet<>();
        for (String k : keys) {
            assertTrue(seen.add(k), "duplicate key " + k);
        }
    }

    /** Every @Value("${key}") without a default in the code must resolve from application.properties. */
    @Test
    void everyRequiredValueKeyInTheCodeIsDefined() throws IOException {
        Pattern p = Pattern.compile("@Value\\(\"\\$\\{([^:}]+)(:[^}]*)?}\"\\)");
        Set<String> missing = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                Matcher m = p.matcher(Files.readString(f));
                while (m.find()) {
                    if (m.group(2) == null && !raw.containsKey(m.group(1))) {
                        missing.add(m.group(1));
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "keys used by @Value but not defined: " + missing);
    }

    /**
     * application-local.properties is git-ignored (developer machine only), so a clean clone
     * or CI build does not have it: the check then reports "skipped" instead of failing.
     */
    @Test
    void localProfileKeepsLocalOnlySettingsOutOfTheMainFile() throws IOException {
        ClassPathResource localFile = new ClassPathResource("application-local.properties");
        org.junit.jupiter.api.Assumptions.assumeTrue(localFile.exists(),
                "application-local.properties is not in the repository (git-ignored)");
        Properties local = new Properties();
        try (var in = localFile.getInputStream()) {
            local.load(in);
        }
        assertEquals("none", local.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("9090", local.getProperty("server.port"));
        for (String key : SECRET_KEYS) {
            assertNull(local.getProperty(key), key + " must not be stored in application-local.properties");
        }
    }
}

package ru.linkshortener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class AppConfigTest {

    @Test
    void readsBundledConfig() throws Exception {
        try (InputStream in = AppConfig.class.getResourceAsStream("/application.properties")) {
            AppConfig config = AppConfig.load(in);
            assertEquals(
                    new AppConfig(Duration.ofDays(1), 10, 1_000_000, Duration.ofSeconds(15), 6, "clck.ru"), config);
        }
    }

    @Test
    void rejectsMissingOrInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> load("link.default.click.limit=2"));
        assertThrows(
                IllegalArgumentException.class,
                () -> load("link.ttl.seconds=-1\nlink.default.click.limit=1\nlink.max.click.limit=1\n"
                        + "cleanup.interval.seconds=1\nshort.code.length=6"));
    }

    private static AppConfig load(String text) throws Exception {
        return AppConfig.load(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
}

package ru.linkshortener;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;

public record AppConfig(
        Duration ttl,
        int defaultClickLimit,
        int maxClickLimit,
        Duration cleanupInterval,
        int codeLength,
        String baseUrl) {

    public static AppConfig load(InputStream in) throws IOException {
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\uFEFF", "");
        Properties p = new Properties();
        p.load(new StringReader(text));
        return new AppConfig(
                Duration.ofSeconds(positive(p, "link.ttl.seconds")),
                (int) positive(p, "link.default.click.limit"),
                (int) positive(p, "link.max.click.limit"),
                Duration.ofSeconds(positive(p, "cleanup.interval.seconds")),
                (int) positive(p, "short.code.length"),
                p.getProperty("short.base.url", "clck.ru").trim());
    }

    private static long positive(Properties p, String key) {
        String raw = p.getProperty(key);
        if (raw == null) {
            throw new IllegalArgumentException("В конфигурации не задан параметр " + key);
        }
        try {
            long value = Long.parseLong(raw.trim());
            if (value > 0 && value <= Integer.MAX_VALUE) {
                return value;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException(key + " должен быть положительным целым числом");
    }
}

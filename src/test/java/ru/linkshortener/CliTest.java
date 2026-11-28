package ru.linkshortener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URI;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class CliTest {

    final StringWriter output = new StringWriter();
    final PrintWriter out = new PrintWriter(output, true);
    URI opened;
    final LinkService service = new LinkService(
            LinkServiceTest.CONFIG,
            () -> Instant.parse("2026-01-01T00:00:00Z"),
            LinkServiceTest.sequence(),
            out::println);
    final Cli cli = new Cli(service, uri -> opened = uri, out, "clck.ru");

    @Test
    void createsLinkAndOpensItInBrowser() {
        cli.execute("create https://www.baeldung.com/java-9-http-client 3");
        cli.execute("clck.ru/a1");

        assertTrue(output.toString().contains("Короткая ссылка: clck.ru/a1"));
        assertTrue(output.toString().contains("Переход 1 из 3"));
        assertEquals(URI.create("https://www.baeldung.com/java-9-http-client"), opened);
    }

    @Test
    void doesNotOpenBrowserWhenLimitExhausted() {
        cli.execute("create https://example.com 1");
        cli.execute("open a1");
        opened = null;
        cli.execute("open a1");

        assertNull(opened);
        assertTrue(output.toString().contains("Уведомление для"));
        assertTrue(output.toString().contains("лимит переходов исчерпан"));
    }

    @Test
    void switchesUsersAndProtectsForeignLinks() {
        cli.execute("create https://example.com/own");
        Matcher uuid = Pattern.compile("UUID: (\\S+)").matcher(output.toString());
        assertTrue(uuid.find());
        cli.execute("newuser");
        cli.execute("create https://example.com/other");
        cli.execute("delete a1");
        cli.execute("switch " + uuid.group(1));
        cli.execute("edit a1 limit 9");

        assertTrue(output.toString().contains("только её владелец"));
        assertTrue(output.toString().contains("Готово: clck.ru/a1 | лимит 9"));
    }

    @Test
    void reportsBadInputAndKeepsRunning() {
        assertTrue(cli.execute("create notaurl"));
        assertTrue(cli.execute("create https://example.com abc"));
        assertTrue(cli.execute("list"));
        assertTrue(cli.execute("switch nope"));
        assertTrue(cli.execute("unknown"));
        assertTrue(cli.execute("help"));
        assertFalse(cli.execute("exit"));

        assertFalse(output.toString().contains("UUID:"));
        assertTrue(output.toString().contains("Ошибка: Некорректный URL"));
        assertTrue(output.toString().contains("Неизвестная команда"));
        assertTrue(output.toString().contains("create <url> [лимит]"));
    }
}

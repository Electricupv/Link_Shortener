package ru.linkshortener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class LinkServiceTest {

    static final AppConfig CONFIG = new AppConfig(Duration.ofDays(1), 5, 100, Duration.ofMillis(50), 6, "clck.ru");

    final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
    final List<String> notifications = Collections.synchronizedList(new ArrayList<>());
    final LinkService service = service(CONFIG, sequence());

    LinkService service(AppConfig config, Supplier<String> codes) {
        return new LinkService(config, now::get, codes, notifications::add);
    }

    static Supplier<String> sequence() {
        AtomicInteger next = new AtomicInteger();
        return () -> "a" + next.incrementAndGet();
    }

    void passTime(Duration duration) {
        now.set(now.get().plus(duration));
    }

    @Test
    void sameUrlGivesDifferentLinksForDifferentUsers() {
        String url = "https://www.baeldung.com/java-9-http-client";
        ShortLink first = service.create(service.newUser(), url, null);
        ShortLink second = service.create(service.newUser(), url, null);

        assertNotEquals(first.code(), second.code());
        assertNotEquals(first.ownerId(), second.ownerId());
    }

    @Test
    void userHasSeveralLinksAndSeesOnlyOwn() {
        UUID user = service.newUser();
        service.create(user, "https://example.com/1", null);
        service.create(user, "https://example.com/2", null);
        service.create(service.newUser(), "https://example.com/3", null);

        assertEquals(2, service.list(user).size());
    }

    @Test
    void retriesWhenCodeCollides() {
        String[] codes = {"same", "same", "other"};
        AtomicInteger i = new AtomicInteger();
        LinkService custom = service(CONFIG, () -> codes[i.getAndIncrement()]);
        UUID user = custom.newUser();

        assertEquals("same", custom.create(user, "https://example.com", null).code());
        assertEquals("other", custom.create(user, "https://example.com", null).code());
    }

    @Test
    void randomCodesHaveConfiguredLength() {
        assertTrue(LinkService.randomCodes(6).get().matches("[0-9A-Za-z]{6}"));
    }

    @Test
    void usesDefaultLimitFromConfig() {
        assertEquals(
                5,
                service.create(service.newUser(), "https://example.com", null).clickLimit());
    }

    @Test
    void rejectsInvalidUrlAndLimit() {
        UUID user = service.newUser();
        assertThrows(LinkException.class, () -> service.create(user, "notaurl", null));
        assertThrows(LinkException.class, () -> service.create(user, "ftp://example.com", null));
        assertThrows(LinkException.class, () -> service.create(user, "https://example.com", 0));
        assertThrows(LinkException.class, () -> service.create(user, "https://example.com", 101));
    }

    @Test
    void acceptsCodeShortUrlAndFullUrl() {
        service.create(service.newUser(), "https://example.com", 10);
        service.open("a1");
        service.open("clck.ru/a1");
        assertEquals(3, service.open("https://clck.ru/a1").clicks());
    }

    @Test
    void blocksAfterClickLimitAndNotifiesOwnerOnce() {
        UUID owner = service.newUser();
        service.create(owner, "https://example.com", 2);

        assertEquals("https://example.com", service.open("a1").url());
        service.open("a1");
        LinkException error = assertThrows(LinkException.class, () -> service.open("a1"));

        assertTrue(error.getMessage().contains("лимит переходов исчерпан"));
        assertEquals(1, notifications.size());
        assertTrue(notifications.get(0).contains(owner.toString()));
    }

    @Test
    void linkLivesForOneDay() {
        service.create(service.newUser(), "https://example.com", 5);
        passTime(Duration.ofHours(23));
        service.open("a1");
        passTime(Duration.ofHours(1));

        assertThrows(LinkException.class, () -> service.open("a1"));
        assertTrue(notifications.get(0).contains("Срок жизни"));
        assertThrows(LinkException.class, () -> service.open("a1"));
    }

    @Test
    void linkWithHourTtlExpiresAfterHour() {
        LinkService hourly =
                service(new AppConfig(Duration.ofHours(1), 5, 100, Duration.ofSeconds(1), 6, "clck.ru"), sequence());
        hourly.create(hourly.newUser(), "https://example.com", 5);
        passTime(Duration.ofMinutes(59));
        hourly.open("a1");
        passTime(Duration.ofMinutes(1));

        assertThrows(LinkException.class, () -> hourly.open("a1"));
    }

    @Test
    void removeExpiredDeletesOnlyStaleLinks() {
        UUID user = service.newUser();
        service.create(user, "https://example.com/old", 5);
        passTime(Duration.ofHours(12));
        service.create(user, "https://example.com/new", 5);
        passTime(Duration.ofHours(12));

        assertEquals(1, service.removeExpired());
        assertEquals(
                List.of("a2"), service.list(user).stream().map(ShortLink::code).toList());
        assertEquals(1, notifications.size());
    }

    @Test
    void cleanupRunsInBackground() throws Exception {
        UUID user = service.newUser();
        service.create(user, "https://example.com", 5);
        passTime(Duration.ofDays(2));

        var executor = Main.startCleanup(service, CONFIG);
        try {
            for (int i = 0; i < 100 && notifications.isEmpty(); i++) {
                Thread.sleep(20);
            }
        } finally {
            executor.shutdownNow();
        }
        assertTrue(notifications.get(0).contains("Срок жизни"));
        assertTrue(service.list(user).isEmpty());
    }

    @Test
    void onlyOwnerCanEditOrDelete() {
        UUID owner = service.newUser();
        UUID stranger = service.newUser();
        service.create(owner, "https://example.com", 5);

        assertThrows(LinkException.class, () -> service.delete(stranger, "a1"));
        assertThrows(LinkException.class, () -> service.setClickLimit(stranger, "a1", 50));
        assertThrows(LinkException.class, () -> service.setUrl(stranger, "a1", "https://evil.example"));
        assertEquals(5, service.list(owner).get(0).clickLimit());

        service.delete(owner, "a1");
        assertTrue(service.list(owner).isEmpty());
    }

    @Test
    void ownerCanRaiseLimitAndChangeUrl() {
        UUID owner = service.newUser();
        service.create(owner, "https://example.com", 1);
        service.open("a1");
        assertThrows(LinkException.class, () -> service.open("a1"));

        service.setClickLimit(owner, "a1", 2);
        service.setUrl(owner, "a1", "https://example.org");

        assertEquals("https://example.org", service.open("a1").url());
        assertThrows(LinkException.class, () -> service.setUrl(owner, "a1", "bad url"));
    }

    @Test
    void unknownLinkIsReported() {
        assertThrows(LinkException.class, () -> service.open("missing"));
    }
}

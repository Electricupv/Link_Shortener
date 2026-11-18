package ru.linkshortener;

import java.net.URI;
import java.net.URISyntaxException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class LinkService {

    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private final AppConfig config;
    private final Supplier<Instant> clock;
    private final Supplier<String> codes;
    private final Map<String, ShortLink> links = new HashMap<>();
    private final Set<UUID> users = new HashSet<>();
    private final Consumer<String> notifier;

    public LinkService(AppConfig config, Supplier<Instant> clock, Supplier<String> codes,  Consumer<String> notifier) {
        this.config = config;
        this.clock = clock;
        this.codes = codes;
        this.notifier = notifier;
    }

    public static Supplier<String> randomCodes(int length){
        SecureRandom random = new SecureRandom();
        return () -> {
            StringBuilder code = new StringBuilder(length);
            for (int i = 0; i < length; i++) {
                code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            return code.toString();
        };
    }

    public synchronized UUID newUser(){
        UUID id = UUID.randomUUID();
        users.add(id);
        return id;
    }

    public synchronized boolean userExists(UUID id){
        return users.contains(id);
    }

    public synchronized ShortLink create(UUID ownerId, String url, Integer clickLimit) {
        String validUrl = validateUrl(url);
        int limit = clickLimit == null ? config.defaultClickLimit() : validateLimit(clickLimit);
        String code = codes.get();
        for (int attempt = 0; links.containsKey(code); attempt++) {
            if (attempt == 100) {
                throw new IllegalStateException("Не удалось подобрать уникальный код");
            }
            code = codes.get();
        }
        ShortLink link = new ShortLink(code, ownerId, validUrl, clock.get().plus(config.ttl()), limit);
        links.put(code, link);
        return link;
    }

    public String shortUrl(ShortLink link){
        return config.baseUrl() + "/" + link.code();
    }

    private int validateLimit(int limit) {
        if (limit < 1 || limit > config.maxClickLimit()) {
            throw new LinkException("Лимит переходов должен быть от 1 до " + config.maxClickLimit() + ".");
        }
        return limit;
    }

    static String validateUrl(String url) {
        try {
            URI uri = new URI(url == null ? "" : url.trim());
            String scheme = uri.getScheme();
            if (("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) && uri.getHost() != null) {
                return uri.toString();
            }
        } catch (URISyntaxException ignored) {
        }
        throw new LinkException("Некорректный URL. Пример: https://example.com/page");
    }


    public Supplier<Instant> getClock() {
        return clock;
    }

    public synchronized ShortLink open(String shortUrl) {
        ShortLink link = find(shortUrl);
        if (link.limitReached()) {
            throw new LinkException("Ссылка " + shortUrl(link) + " недоступна: лимит переходов исчерпан ("
                    + link.clicks() + " из " + link.clickLimit() + ").");
        }
        link.click();
        if (link.limitReached()) {
            notify(
                    link,
                    "Лимит переходов по ссылке " + shortUrl(link) + " исчерпан. Дальнейшие переходы заблокированы.");
        }
        return link;
    }

    private ShortLink find(String shortUrl) {
        ShortLink link = links.get(toCode(shortUrl));
        if (link == null) {
            throw new LinkException("Ссылка не найдена. Возможно, она удалена или срок её жизни истёк.");
        }
        if (link.expiredAt(clock.get())) {
            expire(link);
            throw new LinkException("Срок жизни ссылки " + shortUrl(link) + " истёк. Ссылка удалена.");
        }
        return link;
    }

    private String toCode(String shortUrl) {
        String value = shortUrl == null ? "" : shortUrl.trim().replaceFirst("^https?://", "");
        if (value.startsWith(config.baseUrl() + "/")) {
            value = value.substring(config.baseUrl().length() + 1);
        }
        return value;
    }

    private void notify(ShortLink link, String message) {
        notifier.accept("Уведомление для " + link.ownerId() + ": " + message);
    }

    private void expire(ShortLink link) {
        links.remove(link.code());
        notify(link, "Срок жизни ссылки " + shortUrl(link) + " истёк. Ссылка удалена.");
    }

}

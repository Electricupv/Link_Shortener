package ru.linkshortener;
import java.time.Instant;
import java.util.UUID;

public final class ShortLink {

    private final String code;
    private final UUID ownerId;
    private final Instant expiresAt;
    private String url;
    private int clickLimit;
    private int clicks;

    ShortLink(String code, UUID ownerId, String url, Instant expiresAt, int clickLimit) {
        this.code = code;
        this.ownerId = ownerId;
        this.url = url;
        this.expiresAt = expiresAt;
        this.clickLimit = clickLimit;
    }

    public String code() {
        return code;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public String url() {
        return url;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public int clickLimit() {
        return clickLimit;
    }

    public int clicks() {
        return clicks;
    }

    boolean limitReached() {
        return clicks >= clickLimit;
    }

    boolean expiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    void click() {
        clicks++;
    }

    void setUrl(String url) {
        this.url = url;
    }

    void setClickLimit(int clickLimit) {
        this.clickLimit = clickLimit;
    }
}

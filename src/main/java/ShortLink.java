import java.time.Instant;
import java.util.UUID;

public class ShortLink {
    private final String code;
    private final UUID ownerId;
    private final Instant expiresAt;
    private String url;
    private int clickLimit;
    private int clicks = 0;

    ShortLink(String code, UUID ownerId, String url, Instant expiresAt, int clickLimit) {
        this.code = code;
        this.ownerId = ownerId;
        this.url = url;
        this.expiresAt = expiresAt;
        this.clickLimit = clickLimit;
    }

    boolean limitReached(){
        return clicks >= clickLimit;
    }

    boolean expiredAt(Instant now){
        return expiresAt.isAfter(now);
    }

    void click(){
        clicks++;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public String getUrl() {
        return url;
    }

    public int getClickLimit() {
        return clickLimit;
    }

    public int getClicks() {
        return clicks;
    }

    public String getCode() {
        return code;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public void setClickLimit(int clickLimit) {
        this.clickLimit = clickLimit;
    }
}

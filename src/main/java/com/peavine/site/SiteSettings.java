package com.peavine.site;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;

@ConfigurationProperties("peavine")
record SiteSettings(String publicOrigin, String turnstileSiteKey, String turnstileSecretKey,
                    String openaiApiKey, String openaiModel, String resendApiKey,
                    String contactFrom, String contactTo) {
    boolean chatEnabled() { return spamCheckEnabled() && set(openaiApiKey); }
    boolean contactEnabled() {
        return spamCheckEnabled() && set(resendApiKey) && set(contactFrom) && set(contactTo);
    }
    String host() { return URI.create(publicOrigin).getHost(); }

    private boolean spamCheckEnabled() {
        if (!set(publicOrigin) || !set(turnstileSiteKey) || !set(turnstileSecretKey)) return false;
        try {
            URI uri = URI.create(publicOrigin);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                    && uri.getPath().isEmpty() && uri.getQuery() == null && uri.getFragment() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static boolean set(String value) { return value != null && !value.isBlank(); }

    @Override public String toString() { return "SiteSettings[redacted]"; }
}

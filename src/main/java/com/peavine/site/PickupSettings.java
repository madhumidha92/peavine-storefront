package com.peavine.site;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("peavine")
record PickupSettings(boolean pickupEnabled, String pickupSmsTo, String twilioAccountSid,
                      String twilioApiKeySid, String twilioApiKeySecret, String twilioMessagingServiceSid) {
    boolean ready(SiteSettings site) {
        return pickupEnabled && site.contactEnabled()
            && matches(pickupSmsTo, "\\+1[2-9]\\d{9}")
            && matches(twilioAccountSid, "(?i)AC[0-9a-f]{32}")
            && matches(twilioApiKeySid, "(?i)SK[0-9a-f]{32}")
            && twilioApiKeySecret != null && !twilioApiKeySecret.isBlank()
            && matches(twilioMessagingServiceSid, "(?i)MG[0-9a-f]{32}");
    }
    private static boolean matches(String value, String pattern) { return value != null && value.matches(pattern); }
    @Override public String toString() { return "PickupSettings[redacted]"; }
}

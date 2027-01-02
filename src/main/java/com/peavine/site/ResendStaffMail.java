package com.peavine.site;

import com.peavine.site.authentication.StaffMail;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class ResendStaffMail implements StaffMail {
    private final UpstreamClient client;
    private final String sender;

    ResendStaffMail(UpstreamClient client, @Value("${staff.email-from}") String sender) {
        this.client=client;
        this.sender=sender.strip();
    }

    @Override public boolean enabled() { return !sender.isBlank(); }

    @Override public void sendCode(String email,String code) throws IOException,InterruptedException {
        if (!enabled()) throw new IOException("Staff email unavailable");
        client.sendStaffCode(sender,email,code);
    }
}

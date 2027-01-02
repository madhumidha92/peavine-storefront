package com.peavine.site.authentication;

import java.io.IOException;

public interface StaffMail {
    boolean enabled();
    void sendCode(String email, String code) throws IOException, InterruptedException;
}

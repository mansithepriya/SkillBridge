package com.skillbridge.web.security;

import com.skillbridge.service.PasswordHasher;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Spring Security {@link PasswordEncoder} adapter delegating to {@link PasswordHasher}
 * so the web backend reuses the existing salted PBKDF2-HMAC-SHA256 format without
 * altering stored database hashes or breaking desktop compatibility.
 */
public class SkillBridgePasswordEncoder implements PasswordEncoder {

    @Override
    public String encode(CharSequence rawPassword) {
        if (rawPassword == null || rawPassword.toString().isBlank()) {
            throw new IllegalArgumentException("Password must not be blank.");
        }
        return PasswordHasher.hash(rawPassword.toString());
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        return PasswordHasher.verify(rawPassword.toString(), encodedPassword);
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return false;
    }
}

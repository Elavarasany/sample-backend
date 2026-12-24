package com.villageseva;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;

    public JwtService(@Value("${app.jwt.secret}") String secret) {
        key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)); // fails if under 32 bytes
    }

    public String create(String deviceId) {
        Instant now = Instant.now();
        return Jwts.builder().subject(deviceId).issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofDays(180)))).signWith(key).compact();
    }

    /** Throws if the token is invalid or expired. */
    public String deviceId(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject();
    }
}

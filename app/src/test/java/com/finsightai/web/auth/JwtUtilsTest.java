package com.finsightai.web.auth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class JwtUtilsTest {

    private String makeJwt(String payloadJson) {
        String header = encodeUrl("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = encodeUrl(payloadJson);
        String sig = encodeUrl("sample-signature-bytes");
        return header + "." + payload + "." + sig;
    }

    private String encodeUrl(String text) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void recognizesValidThreePartJwt() {
        String jwt = makeJwt("{\"sub\":\"user@example.com\",\"exp\":2000000000}");
        assertTrue(JwtUtils.looksLikeJwt(jwt));
    }

    @Test
    public void rejectsNonJwtValues() {
        assertFalse(JwtUtils.looksLikeJwt(null));
        assertFalse(JwtUtils.looksLikeJwt(""));
        assertFalse(JwtUtils.looksLikeJwt("plain-text-token"));
        assertFalse(JwtUtils.looksLikeJwt("part1.part2"));
        assertFalse(JwtUtils.looksLikeJwt("part1.not-json.part3"));
    }

    @Test
    public void extractsExpiryAndDetectsExpiredToken() {
        String jwt = makeJwt("{\"sub\":\"u1\",\"exp\":1700000000}");
        assertEquals(1700000000L, JwtUtils.extractExpirySeconds(jwt));
        assertFalse(JwtUtils.isExpired(jwt, 1699999000L, 60L));
        assertTrue(JwtUtils.isExpired(jwt, 1699999950L, 60L));
        assertTrue(JwtUtils.isExpired(jwt, 1700000005L, 0L));
    }

    @Test
    public void tokenWithoutExpIsNotMarkedExpiredLocally() {
        String jwt = makeJwt("{\"sub\":\"u1\"}");
        assertEquals(-1L, JwtUtils.extractExpirySeconds(jwt));
        assertFalse(JwtUtils.isExpired(jwt, 1900000000L, 60L));
    }
}

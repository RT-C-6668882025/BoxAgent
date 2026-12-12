package io.boxagent;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;

final class LinkCipher {
    private static final SecureRandom RNG = new SecureRandom();
    private static final String PREFIX = "boxagent:link:v1:";
    private final SecretKeySpec key;
    final String topic;
    private final Map<String, Long> seen = new HashMap<>();

    static String create() {
        byte[] secret = new byte[32];
        RNG.nextBytes(secret);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
    }

    LinkCipher(String code) throws GeneralSecurityException {
        if (!code.startsWith(PREFIX) || code.length() != PREFIX.length()+43)
            throw new IllegalArgumentException();
        byte[] secret = Base64.getUrlDecoder().decode(code.substring(PREFIX.length()));
        if (secret.length != 32) throw new IllegalArgumentException();
        key = new SecretKeySpec(secret, "AES");
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret);
        topic = "boxagent/v1/" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    byte[] seal(String channel, byte[] plain) throws GeneralSecurityException {
        byte[] nonce = new byte[12];
        RNG.nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
        cipher.updateAAD(channel.getBytes(StandardCharsets.UTF_8));
        byte[] packet = Arrays.copyOf(nonce, 12 + cipher.getOutputSize(plain.length));
        cipher.doFinal(plain, 0, plain.length, packet, 12);
        return packet;
    }

    synchronized byte[] open(String channel, byte[] packet, long now) throws GeneralSecurityException {
        if (packet.length < 28 || packet.length > 600000) throw new GeneralSecurityException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, packet, 0, 12));
        cipher.updateAAD(channel.getBytes(StandardCharsets.UTF_8));
        byte[] data = cipher.doFinal(packet, 12, packet.length - 12);
        String nonce = Base64.getEncoder().encodeToString(Arrays.copyOf(packet,12));
        seen.values().removeIf(value -> value < now);
        if (seen.size() >= 512 || seen.putIfAbsent(nonce,now+90000L) != null)
            throw new GeneralSecurityException();
        return data;
    }
}

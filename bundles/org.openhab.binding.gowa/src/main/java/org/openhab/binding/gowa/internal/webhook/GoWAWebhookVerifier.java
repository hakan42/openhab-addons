/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.gowa.internal.webhook;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * The {@link GoWAWebhookVerifier} checks the signature GoWA puts on every webhook delivery.
 * The signature is an HMAC SHA256 over {@code <timestamp>.<raw body>}; the timestamp is part of the
 * signed text so a captured delivery cannot be replayed later.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
public final class GoWAWebhookVerifier {

    /** Deliveries with a timestamp further from the current time than this are refused. */
    public static final long MAX_AGE_SECONDS = 300;

    private static final String ALGORITHM = "HmacSHA256";
    private static final String PREFIX = "sha256=";

    private GoWAWebhookVerifier() {
    }

    /**
     * @param secret the shared webhook secret
     * @param timestamp the value of the {@code X-Webhook-Timestamp} header
     * @param signature the value of the {@code X-Webhook-Signature-256} header
     * @param body the raw request body
     * @param nowEpochSeconds the current time in seconds since the epoch
     * @return true if the delivery is signed with the secret and is recent
     */
    public static boolean verify(String secret, @Nullable String timestamp, @Nullable String signature, byte[] body,
            long nowEpochSeconds) {
        if (secret.isEmpty() || timestamp == null || signature == null || !signature.startsWith(PREFIX)) {
            return false;
        }
        long sentAt;
        byte[] given;
        try {
            sentAt = Long.parseLong(timestamp.trim());
            given = HexFormat.of().parseHex(signature.substring(PREFIX.length()));
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (Math.abs(nowEpochSeconds - sentAt) > MAX_AGE_SECONDS) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            mac.update(body);
            return MessageDigest.isEqual(mac.doFinal(), given);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }
}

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

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.openhab.binding.gowa.internal.WebhookSigner;

/**
 * Tests {@link GoWAWebhookVerifier}.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
class GoWAWebhookVerifierTest {

    private static final String SECRET = "s3cret-value";
    private static final long NOW = 1_800_000_000L;
    private static final byte[] BODY = "{\"event\":\"message\"}".getBytes(StandardCharsets.UTF_8);

    private static String signed(String secret, long timestamp, byte[] body) {
        return WebhookSigner.sign(secret, Long.toString(timestamp), body);
    }

    @Test
    void acceptsAFreshCorrectlySignedDelivery() {
        assertTrue(GoWAWebhookVerifier.verify(SECRET, Long.toString(NOW), signed(SECRET, NOW, BODY), BODY, NOW));
    }

    @Test
    void acceptsTheEdgeOfTheAllowedAge() {
        long old = NOW - GoWAWebhookVerifier.MAX_AGE_SECONDS;
        assertTrue(GoWAWebhookVerifier.verify(SECRET, Long.toString(old), signed(SECRET, old, BODY), BODY, NOW));
    }

    @Test
    void refusesAWrongSecret() {
        assertFalse(GoWAWebhookVerifier.verify(SECRET, Long.toString(NOW), signed("other", NOW, BODY), BODY, NOW));
    }

    @Test
    void refusesAChangedBody() {
        byte[] changed = "{\"event\":\"other\"}".getBytes(StandardCharsets.UTF_8);
        assertFalse(GoWAWebhookVerifier.verify(SECRET, Long.toString(NOW), signed(SECRET, NOW, BODY), changed, NOW));
    }

    @Test
    void refusesAReplayedOldDelivery() {
        long old = NOW - GoWAWebhookVerifier.MAX_AGE_SECONDS - 1;
        assertFalse(GoWAWebhookVerifier.verify(SECRET, Long.toString(old), signed(SECRET, old, BODY), BODY, NOW));
    }

    @Test
    void refusesATimestampFromTheFuture() {
        long future = NOW + GoWAWebhookVerifier.MAX_AGE_SECONDS + 1;
        assertFalse(GoWAWebhookVerifier.verify(SECRET, Long.toString(future), signed(SECRET, future, BODY), BODY, NOW));
    }

    @Test
    void refusesAChangedTimestampWithTheOldSignature() {
        String signature = signed(SECRET, NOW, BODY);
        assertFalse(GoWAWebhookVerifier.verify(SECRET, Long.toString(NOW + 1), signature, BODY, NOW));
    }

    @Test
    void refusesMissingOrMalformedHeaders() {
        String signature = signed(SECRET, NOW, BODY);
        String timestamp = Long.toString(NOW);
        assertFalse(GoWAWebhookVerifier.verify(SECRET, null, signature, BODY, NOW));
        assertFalse(GoWAWebhookVerifier.verify(SECRET, timestamp, null, BODY, NOW));
        assertFalse(GoWAWebhookVerifier.verify(SECRET, "yesterday", signature, BODY, NOW));
        assertFalse(GoWAWebhookVerifier.verify(SECRET, timestamp, signature.substring("sha256=".length()), BODY, NOW));
        assertFalse(GoWAWebhookVerifier.verify(SECRET, timestamp, "sha256=nothex", BODY, NOW));
        assertFalse(GoWAWebhookVerifier.verify(SECRET, timestamp, "sha256=", BODY, NOW));
    }

    @Test
    void refusesEverythingWithoutASecret() {
        assertFalse(GoWAWebhookVerifier.verify("", Long.toString(NOW), signed(SECRET, NOW, BODY), BODY, NOW));
    }
}

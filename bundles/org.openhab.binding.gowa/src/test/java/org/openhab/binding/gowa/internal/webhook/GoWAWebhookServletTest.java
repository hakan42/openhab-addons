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
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests {@link GoWAWebhookServlet}.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
class GoWAWebhookServletTest {

    private final GoWAWebhookServlet servlet = new GoWAWebhookServlet();
    private final AtomicReference<byte @Nullable []> receivedBody = new AtomicReference<>();
    private final AtomicReference<@Nullable String> receivedTimestamp = new AtomicReference<>();
    private final AtomicReference<@Nullable String> receivedSignature = new AtomicReference<>();
    private final GoWAWebhookReceiver receiver = (body, timestamp, signature) -> {
        receivedBody.set(body);
        receivedTimestamp.set(timestamp);
        receivedSignature.set(signature);
        return 200;
    };

    private static ServletInputStream stream(byte[] bytes) {
        ByteArrayInputStream in = new ByteArrayInputStream(bytes);
        return new ServletInputStream() {
            @Override
            public int read() {
                return in.read();
            }

            @Override
            public boolean isFinished() {
                return in.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(@Nullable ReadListener listener) {
            }
        };
    }

    private int post(@Nullable String pathInfo, byte[] body, long declaredLength) throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getMethod()).thenReturn("POST");
        when(request.getPathInfo()).thenReturn(pathInfo);
        when(request.getContentLengthLong()).thenReturn(declaredLength);
        when(request.getInputStream()).thenReturn(stream(body));
        when(request.getHeader("X-Webhook-Timestamp")).thenReturn("123");
        when(request.getHeader("X-Webhook-Signature-256")).thenReturn("sha256=ab");
        servlet.service(request, response);
        org.mockito.ArgumentCaptor<Integer> status = org.mockito.ArgumentCaptor.forClass(Integer.class);
        verify(response).setStatus(status.capture());
        return status.getValue();
    }

    @Test
    void handsTheDeliveryToTheNamedThing() throws Exception {
        servlet.register("alerts", receiver);
        byte[] body = "{\"event\":\"message\"}".getBytes(StandardCharsets.UTF_8);

        assertEquals(200, post("/alerts", body, body.length));

        assertArrayEquals(body, receivedBody.get());
        assertEquals("123", receivedTimestamp.get());
        assertEquals("sha256=ab", receivedSignature.get());
    }

    @Test
    void unknownOrMalformedPathsAreNotFound() throws Exception {
        servlet.register("alerts", receiver);
        byte[] body = new byte[0];

        assertEquals(404, post("/other", body, 0));
        assertEquals(404, post("/alerts/extra", body, 0));
        assertEquals(404, post("/", body, 0));
        assertEquals(404, post(null, body, 0));
        assertNull(receivedBody.get());
    }

    @Test
    void unregisteredThingsAreNotFound() throws Exception {
        servlet.register("alerts", receiver);
        servlet.unregister("alerts", receiver);
        assertEquals(404, post("/alerts", new byte[0], 0));
    }

    @Test
    void anotherReceiverIsNotUnregistered() throws Exception {
        servlet.register("alerts", receiver);
        servlet.unregister("alerts", (b, t, s) -> 500);
        assertEquals(200, post("/alerts", new byte[0], 0));
    }

    @Test
    void refusesTooLargeBodies() throws Exception {
        servlet.register("alerts", receiver);
        assertEquals(413, post("/alerts", new byte[0], GoWAWebhookServlet.MAX_BODY_BYTES + 1L));
        byte[] big = new byte[GoWAWebhookServlet.MAX_BODY_BYTES + 1];
        assertEquals(413, post("/alerts", big, -1));
        assertNull(receivedBody.get());
    }

    @Test
    void passesTheReceiversStatusOn() throws Exception {
        servlet.register("alerts", (b, t, s) -> 401);
        assertEquals(401, post("/alerts", new byte[0], 0));
    }
}

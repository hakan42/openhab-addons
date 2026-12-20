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
package org.openhab.binding.gowa.internal.api;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Objects;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openhab.binding.gowa.internal.FakeGoWAServer;
import org.openhab.binding.gowa.internal.api.GoWAApiException.Kind;

/**
 * Tests {@link GoWAApiClient} against a local HTTP server.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
class GoWAApiClientTest {

    private @Nullable FakeGoWAServer fake;
    private @Nullable HttpClient httpClient;

    @BeforeEach
    void setUp() throws Exception {
        fake = new FakeGoWAServer();
        HttpClient c = new HttpClient();
        c.start();
        httpClient = c;
    }

    @AfterEach
    void tearDown() throws Exception {
        HttpClient c = httpClient;
        if (c != null) {
            c.stop();
        }
        FakeGoWAServer f = fake;
        if (f != null) {
            f.close();
        }
    }

    private FakeGoWAServer server() {
        return Objects.requireNonNull(fake);
    }

    private GoWAApiClient client() {
        return new GoWAApiClient(Objects.requireNonNull(httpClient), server().baseUrl() + "/", "user", "secret",
                "dev 1");
    }

    @Test
    void sendMessageSendsAuthenticatedJsonAndReturnsMessageId() throws Exception {
        server().response = "{\"code\":\"SUCCESS\",\"results\":{\"message_id\":\"ABC123\",\"status\":\"ok\"}}";

        assertEquals("ABC123", client().sendMessage("491701234567", "Hello"));

        assertEquals("/send/message", server().lastPath.get());
        assertEquals("{\"phone\":\"491701234567\",\"message\":\"Hello\"}", server().lastBody.get());
        assertEquals("Basic dXNlcjpzZWNyZXQ=", server().lastAuth.get());
        assertEquals("dev 1", server().lastDevice.get());
    }

    @Test
    void sendPromptSendsQuickReplyButtons() throws Exception {
        server().response = "{\"results\":{\"message_id\":\"M1\"}}";

        String id = client().sendPrompt("491701234567", "Lights off?",
                List.of(GoWADto.Button.quickReply("yes", "Yes"), GoWADto.Button.quickReply("no", "No")));

        assertEquals("M1", id);
        assertEquals("/send/interactive", server().lastPath.get());
        assertEquals(
                "{\"phone\":\"491701234567\",\"body\":\"Lights off?\",\"buttons\":["
                        + "{\"name\":\"quick_reply\",\"params\":{\"display_text\":\"Yes\",\"id\":\"yes\"}},"
                        + "{\"name\":\"quick_reply\",\"params\":{\"display_text\":\"No\",\"id\":\"no\"}}]}",
                server().lastBody.get());
    }

    @Test
    void sendPromptRejectsEmptyAndTooManyButtons() throws Exception {
        GoWAApiClient client = client();
        assertEquals(Kind.REQUEST,
                assertThrows(GoWAApiException.class, () -> client.sendPrompt("1", "t", List.of())).getKind());
        List<GoWADto.Button> eleven = java.util.stream.IntStream.range(0, 11)
                .mapToObj(i -> GoWADto.Button.quickReply("id" + i, "L" + i)).toList();
        assertEquals(Kind.REQUEST,
                assertThrows(GoWAApiException.class, () -> client.sendPrompt("1", "t", eleven)).getKind());
        assertNull(server().lastPath.get(), "nothing may be sent for an invalid prompt");
    }

    @Test
    void sendPromptRejectsBlankButtonLabels() throws Exception {
        GoWAApiClient client = client();
        List<GoWADto.Button> blank = List.of(GoWADto.Button.quickReply("yes", " "));
        assertEquals(Kind.REQUEST,
                assertThrows(GoWAApiException.class, () -> client.sendPrompt("1", "t", blank)).getKind());
        assertNull(server().lastPath.get());
    }

    @Test
    void deviceStatusIsParsedAndDeviceIdEscaped() throws Exception {
        server().response = "{\"results\":{\"device_id\":\"dev 1\",\"is_connected\":true,\"is_logged_in\":false}}";

        GoWADeviceStatus deviceStatus = client().getDeviceStatus();

        assertTrue(deviceStatus.connected());
        assertFalse(deviceStatus.loggedIn());
        assertEquals("/devices/dev%201/status", server().lastPath.get());
    }

    @Test
    void unauthorizedIsAnAuthenticationError() throws Exception {
        server().status = 401;
        server().response = "{\"message\":\"unauthorized\"}";
        assertEquals(Kind.AUTHENTICATION,
                assertThrows(GoWAApiException.class, () -> client().getDeviceStatus()).getKind());
    }

    @Test
    void tooManyRequestsReportsRetryAfter() throws Exception {
        server().status = 429;
        server().retryAfter = "30";
        GoWAApiException e = assertThrows(GoWAApiException.class, () -> client().sendMessage("1", "x"));
        assertEquals(Kind.RATE_LIMITED, e.getKind());
        assertEquals(30, e.getRetryAfterSeconds());
        assertTrue(String.valueOf(e.getMessage()).contains("30"));
    }

    @Test
    void serverErrorCarriesTheGatewayMessage() throws Exception {
        server().status = 500;
        server().response = "{\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"you are not loggin\"}";
        GoWAApiException e = assertThrows(GoWAApiException.class, () -> client().sendMessage("1", "x"));
        assertEquals(Kind.REQUEST, e.getKind());
        assertTrue(String.valueOf(e.getMessage()).contains("you are not loggin"));
    }

    @Test
    void sendWithoutMessageIdFails() throws Exception {
        server().response = "{\"results\":{}}";
        assertEquals(Kind.REQUEST,
                assertThrows(GoWAApiException.class, () -> client().sendMessage("1", "x")).getKind());
    }

    @Test
    void unreachableGatewayIsACommunicationError() throws Exception {
        GoWAApiClient dead = new GoWAApiClient(Objects.requireNonNull(httpClient), "http://127.0.0.1:1", "u", "p", "d");
        assertEquals(Kind.COMMUNICATION, assertThrows(GoWAApiException.class, dead::getDeviceStatus).getKind());
    }
}

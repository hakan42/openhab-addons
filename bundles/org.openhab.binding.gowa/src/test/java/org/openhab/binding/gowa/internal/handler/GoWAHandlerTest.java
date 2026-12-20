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
package org.openhab.binding.gowa.internal.handler;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Objects;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.openhab.binding.gowa.internal.FakeGoWAServer;
import org.openhab.binding.gowa.internal.GoWABindingConstants;
import org.openhab.binding.gowa.internal.WebhookSigner;
import org.openhab.binding.gowa.internal.webhook.GoWAWebhookServlet;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ThingBuilder;

/**
 * Tests {@link GoWAHandler} against a local HTTP server.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
class GoWAHandlerTest {

    private static final int WAIT_MS = 10_000;
    private static final String STATUS_LOGGED_IN = "{\"results\":{\"is_connected\":true,\"is_logged_in\":true}}";

    private final GoWAWebhookServlet servlet = new GoWAWebhookServlet();
    private @Nullable FakeGoWAServer fake;
    private @Nullable HttpClient httpClient;
    private @Nullable GoWAHandler handler;
    private @Nullable ThingHandlerCallback callback;

    @BeforeEach
    void setUp() throws Exception {
        fake = new FakeGoWAServer();
        HttpClient c = new HttpClient();
        c.start();
        httpClient = c;
    }

    @AfterEach
    void tearDown() throws Exception {
        GoWAHandler h = handler;
        if (h != null) {
            h.dispose();
        }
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

    private ThingHandlerCallback callback() {
        return Objects.requireNonNull(callback);
    }

    private GoWAHandler start(Configuration configuration) {
        Thing thing = ThingBuilder.create(GoWABindingConstants.THING_TYPE_GATEWAY, new ThingUID("gowa", "gateway", "t"))
                .withConfiguration(configuration).build();
        GoWAHandler h = new GoWAHandler(thing, Objects.requireNonNull(httpClient), servlet);
        ThingHandlerCallback cb = mock(ThingHandlerCallback.class);
        h.setCallback(cb);
        callback = cb;
        handler = h;
        h.initialize();
        return h;
    }

    private Configuration config(String baseUrl, String user, String password, String deviceId, String recipient) {
        Configuration c = new Configuration();
        c.put("minSendInterval", 0);
        c.put("baseUrl", baseUrl);
        c.put("username", user);
        c.put("password", password);
        c.put("deviceId", deviceId);
        c.put("defaultRecipient", recipient);
        return c;
    }

    private Configuration validConfig() {
        return config(server().baseUrl(), "user", "secret", "dev", "491701234567");
    }

    private ThingStatusInfo awaitStatus(ThingStatus status) {
        return awaitStatus(status, null);
    }

    /** Waits until the status (and, if given, the detail) has been reported and returns it. */
    private ThingStatusInfo awaitStatus(ThingStatus status, @Nullable ThingStatusDetail detail) {
        ArgumentCaptor<ThingStatusInfo> captor = ArgumentCaptor.forClass(ThingStatusInfo.class);
        verify(callback(), timeout(WAIT_MS).atLeastOnce()).statusUpdated(any(),
                argThat(info -> info.getStatus() == status && (detail == null || info.getStatusDetail() == detail)));
        verify(callback(), atLeastOnce()).statusUpdated(any(), captor.capture());
        return captor.getAllValues().stream()
                .filter(i -> i.getStatus() == status && (detail == null || i.getStatusDetail() == detail)).findFirst()
                .orElseThrow();
    }

    @Test
    void missingParametersAreAConfigurationError() {
        start(config("", "", "", "", ""));

        ThingStatusInfo info = awaitStatus(ThingStatus.OFFLINE);
        assertEquals(ThingStatusDetail.CONFIGURATION_ERROR, info.getStatusDetail());
        assertNull(server().lastPath.get(), "the gateway must not be contacted");
    }

    @Test
    void invalidUrlIsAConfigurationError() {
        start(config("not a url", "u", "p", "d", ""));

        assertEquals(ThingStatusDetail.CONFIGURATION_ERROR, awaitStatus(ThingStatus.OFFLINE).getStatusDetail());
    }

    @Test
    void nonHttpUrlIsAConfigurationError() {
        start(config("ftp://gateway.example.org", "u", "p", "d", ""));

        assertEquals(ThingStatusDetail.CONFIGURATION_ERROR, awaitStatus(ThingStatus.OFFLINE).getStatusDetail());
    }

    @Test
    void loggedInConnectedDeviceIsOnline() {
        server().response = STATUS_LOGGED_IN;

        start(validConfig());

        awaitStatus(ThingStatus.ONLINE);
        assertEquals("/devices/dev/status", server().lastPath.get());
        assertEquals("dev", server().lastDevice.get());
    }

    @Test
    void deviceThatIsNotLoggedInWaitsForPairing() {
        server().response = "{\"results\":{\"is_connected\":true,\"is_logged_in\":false}}";

        start(validConfig());

        awaitStatus(ThingStatus.OFFLINE, ThingStatusDetail.AUTHORIZATION_PENDING);
    }

    @Test
    void loggedInButDisconnectedDeviceIsACommunicationError() {
        server().response = "{\"results\":{\"is_connected\":false,\"is_logged_in\":true}}";

        start(validConfig());

        assertEquals(ThingStatusDetail.COMMUNICATION_ERROR, awaitStatus(ThingStatus.OFFLINE).getStatusDetail());
    }

    @Test
    void rejectedCredentialsAreAConfigurationError() {
        server().status = 401;

        start(validConfig());

        assertEquals(ThingStatusDetail.CONFIGURATION_ERROR, awaitStatus(ThingStatus.OFFLINE).getStatusDetail());
    }

    @Test
    void unreachableGatewayIsACommunicationError() {
        start(config("http://127.0.0.1:1", "u", "p", "d", ""));

        ThingStatusInfo info = awaitStatus(ThingStatus.OFFLINE);
        assertEquals(ThingStatusDetail.COMMUNICATION_ERROR, info.getStatusDetail());
        assertTrue(String.valueOf(info.getDescription()).startsWith("@text/offline.communication-error ["),
                "the description must be a translatable text key");
    }

    @Test
    void sendMessageUsesTheDefaultRecipientWhenNoneIsGiven() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);

        server().response = "{\"results\":{\"message_id\":\"M1\"}}";
        assertEquals("M1", h.sendMessage(null, "Hello"));
        assertEquals("{\"phone\":\"491701234567\",\"message\":\"Hello\"}", server().lastBody.get());

        assertEquals("M1", h.sendMessage("  ", "Hello"));
        assertEquals("M1", h.sendMessage("49301111", "Hello"));
        assertEquals("{\"phone\":\"49301111\",\"message\":\"Hello\"}", server().lastBody.get());
    }

    @Test
    void sendMessageWithoutAnyRecipientSendsNothing() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(config(server().baseUrl(), "user", "secret", "dev", ""));
        awaitStatus(ThingStatus.ONLINE);
        server().lastPath.set(null);

        assertNull(h.sendMessage(null, "Hello"));
        assertNull(server().lastPath.get(), "nothing may be sent without a recipient");
    }

    @Test
    void sendPromptUsesTheLabelsAsButtonIds() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);

        server().response = "{\"results\":{\"message_id\":\"P1\"}}";
        assertEquals("P1", h.sendPrompt(null, "Lights off?", List.of("Yes", "No")));

        assertEquals("/send/interactive", server().lastPath.get());
        String body = Objects.requireNonNull(server().lastBody.get());
        assertTrue(body.contains("\"params\":{\"display_text\":\"Yes\",\"id\":\"Yes\"}"), body);
        assertTrue(body.contains("\"params\":{\"display_text\":\"No\",\"id\":\"No\"}"), body);
    }

    @Test
    void aButtonMayHaveItsOwnId() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);

        server().response = "{\"results\":{\"message_id\":\"P1\"}}";
        assertEquals("P1", h.sendPrompt(null, "Lights off?", List.of("lights_off = Yes", "lights_keep=No, x=y")));

        String body = Objects.requireNonNull(server().lastBody.get());
        assertTrue(body.contains("\"display_text\":\"Yes\",\"id\":\"lights_off\""), body);
        assertTrue(body.contains("\"display_text\":\"No, x\\u003dy\",\"id\":\"lights_keep\""), body);
    }

    @Test
    void buttonsWithUnusableIdsAreNotSent() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);
        server().lastPath.set(null);

        assertNull(h.sendPrompt(null, "Q?", List.of("a=Yes", "a=No")), "the ids must differ");
        assertNull(h.sendPrompt(null, "Q?", List.of("=Yes")), "the id must not be blank");
        assertNull(h.sendPrompt(null, "Q?", List.of("a=")), "the label must not be blank");
        assertNull(server().lastPath.get(), "nothing may be sent");
    }

    @Test
    void theDecisionReportsTheButtonIdNotItsLabel() {
        GoWAHandler h = startWithWebhook();
        server().response = "{\"results\":{\"message_id\":\"P1\"}}";
        assertEquals("P1", h.sendPrompt(null, "Lights off?", List.of("lights_off=Yes")));

        assertEquals(200, deliver(h, WebhookSigner.answerBody("A1", RECIPIENT_JID, "P1", "lights_off")));

        assertTriggered("lights_off", 1);
    }

    @Test
    void failedSendReturnsNull() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);

        server().status = 500;
        server().response = "{\"message\":\"you are not loggin\"}";
        assertNull(h.sendMessage(null, "Hello"));
        assertNull(h.sendPrompt(null, "Q?", List.of()), "an empty button list is rejected");
    }

    @Test
    void sendsArePausedAfterTheGatewayAsksToSlowDown() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);

        server().status = 429;
        server().retryAfter = "120";
        assertNull(h.sendMessage(null, "first"));
        assertEquals("/send/message", server().lastPath.get());

        server().lastPath.set(null);
        server().status = 200;
        server().response = "{\"results\":{\"message_id\":\"M2\"}}";
        assertNull(h.sendMessage(null, "second"), "sending is paused");
        assertNull(h.sendPrompt(null, "third", List.of("Yes")), "sending is paused");
        assertNull(server().lastPath.get(), "a paused handler must not contact the gateway");
    }

    @Test
    void sendingAfterDisposeReturnsNull() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);
        h.dispose();

        server().lastPath.set(null);

        assertNull(h.sendMessage(null, "Hello"));
        assertNull(server().lastPath.get());
    }

    @Test
    void handlerAdvertisesTheActions() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        assertEquals(1, h.getServices().size());
        awaitStatus(ThingStatus.ONLINE);
    }

    private static final String SECRET = "test-secret";
    private static final String RECIPIENT = "491701234567";
    private static final String RECIPIENT_JID = RECIPIENT + "@s.whatsapp.net";

    private GoWAHandler startWithWebhook() {
        Configuration c = validConfig();
        c.put("webhookSecret", SECRET);
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(c);
        awaitStatus(ThingStatus.ONLINE);
        return h;
    }

    /** Sends a prompt through the handler and returns the message id the gateway reported. */
    private String sendPrompt(GoWAHandler h, String promptId) {
        server().response = "{\"results\":{\"message_id\":\"" + promptId + "\"}}";
        assertEquals(promptId, h.sendPrompt(null, "Lights off?", List.of("Yes", "No")));
        return promptId;
    }

    private int deliver(GoWAHandler h, String body, String secret, long timestamp) {
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String ts = Long.toString(timestamp);
        return h.receive(bytes, ts, WebhookSigner.sign(secret, ts, bytes));
    }

    private int deliver(GoWAHandler h, String body) {
        return deliver(h, body, SECRET, java.time.Instant.now().getEpochSecond());
    }

    private void assertTriggered(String event, int times) {
        verify(callback(), times(times)).channelTriggered(any(), eq(new ChannelUID("gowa:gateway:t:decision")),
                eq(event));
    }

    private void assertNothingTriggered() {
        verify(callback(), never()).channelTriggered(any(), any(), any());
    }

    @Test
    void anAnswerFromTheRecipientTriggersTheDecision() {
        GoWAHandler h = startWithWebhook();
        String promptId = sendPrompt(h, "P1");

        assertEquals(200, deliver(h, WebhookSigner.answerBody("A1", RECIPIENT_JID, promptId, "Yes")));

        assertTriggered("Yes", 1);
    }

    @Test
    void aPromptIsAnsweredOnlyOnce() {
        GoWAHandler h = startWithWebhook();
        String promptId = sendPrompt(h, "P1");
        String body = WebhookSigner.answerBody("A1", RECIPIENT_JID, promptId, "Yes");

        assertEquals(200, deliver(h, body));
        assertEquals(200, deliver(h, body), "a redelivery is acknowledged");
        assertEquals(200, deliver(h, WebhookSigner.answerBody("A2", RECIPIENT_JID, promptId, "No")));

        assertTriggered("Yes", 1);
        verify(callback(), times(1)).channelTriggered(any(), any(), any());
    }

    @Test
    void anAnswerFromSomeoneElseIsIgnored() {
        GoWAHandler h = startWithWebhook();
        String promptId = sendPrompt(h, "P1");

        assertEquals(200, deliver(h, WebhookSigner.answerBody("A1", "491709999999@s.whatsapp.net", promptId, "Yes")));

        assertNothingTriggered();
    }

    @Test
    void anAnswerToAnUnknownPromptOrButtonIsIgnored() {
        GoWAHandler h = startWithWebhook();
        String promptId = sendPrompt(h, "P1");

        assertEquals(200, deliver(h, WebhookSigner.answerBody("A1", RECIPIENT_JID, "unknown", "Yes")));
        assertEquals(200, deliver(h, WebhookSigner.answerBody("A2", RECIPIENT_JID, promptId, "Maybe")));

        assertNothingTriggered();
    }

    @Test
    void aTextMessagePromptIsNotAnswerable() {
        GoWAHandler h = startWithWebhook();
        server().response = "{\"results\":{\"message_id\":\"T1\"}}";
        assertEquals("T1", h.sendMessage(null, "Just a note"));

        assertEquals(200, deliver(h, WebhookSigner.answerBody("A1", RECIPIENT_JID, "T1", "Yes")));

        assertNothingTriggered();
    }

    @Test
    void deliveriesWithABadSignatureAreRefused() {
        GoWAHandler h = startWithWebhook();
        String promptId = sendPrompt(h, "P1");
        String body = WebhookSigner.answerBody("A1", RECIPIENT_JID, promptId, "Yes");
        long now = java.time.Instant.now().getEpochSecond();

        assertEquals(401, deliver(h, body, "wrong-secret", now));
        assertEquals(401, deliver(h, body, SECRET, now - 3600), "an old delivery is a replay");
        assertEquals(401, h.receive(body.getBytes(java.nio.charset.StandardCharsets.UTF_8), null, null));
        assertNothingTriggered();

        assertEquals(200, deliver(h, body), "the prompt is still open for a genuine answer");
        assertTriggered("Yes", 1);
    }

    @Test
    void malformedBodiesAreRefusedAndReceiptsAcknowledged() {
        GoWAHandler h = startWithWebhook();

        assertEquals(400, deliver(h, "not json"));
        assertEquals(200, deliver(h, "{\"event\":\"message.ack\",\"payload\":{\"ids\":[\"P1\"]}}"));
        assertNothingTriggered();
    }

    @Test
    void withoutASecretNothingIsReceived() {
        server().response = STATUS_LOGGED_IN;
        GoWAHandler h = start(validConfig());
        awaitStatus(ThingStatus.ONLINE);
        sendPrompt(h, "P1");

        assertEquals(404, deliver(h, WebhookSigner.answerBody("A1", RECIPIENT_JID, "P1", "Yes")));
        assertNothingTriggered();
    }

    @Test
    void theHandlerOnlyReceivesWhileItIsInitialised() throws Exception {
        GoWAHandler h = startWithWebhook();
        String body = WebhookSigner.answerBody("A1", RECIPIENT_JID, "P1", "Yes");
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String ts = Long.toString(java.time.Instant.now().getEpochSecond());

        h.dispose();

        assertEquals(404, h.receive(bytes, ts, WebhookSigner.sign(SECRET, ts, bytes)));
    }
}

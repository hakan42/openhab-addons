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
 * Tests {@link GoWAWebhookEvent}.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
class GoWAWebhookEventTest {

    private static byte[] bytes(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void readsAButtonTap() throws Exception {
        String body = WebhookSigner.answerBody("A1", "491701234567@s.whatsapp.net", "P1", "yes");

        GoWAWebhookEvent.Answer answer = GoWAWebhookEvent.parseAnswer(bytes(body));

        assertEquals(new GoWAWebhookEvent.Answer("A1", "491701234567@s.whatsapp.net", "P1", "yes"), answer);
    }

    @Test
    void readsATapThatOnlyCarriesTheSelection() throws Exception {
        String body = "{\"event\":\"message\",\"payload\":{\"id\":\"A2\",\"from\":\"49170@s.whatsapp.net\","
                + "\"replied_to_id\":\"P2\",\"selection\":{\"kind\":\"list\",\"selected_id\":\"row1\"}}}";

        GoWAWebhookEvent.Answer answer = GoWAWebhookEvent.parseAnswer(bytes(body));

        assertNotNull(answer);
        assertEquals("row1", answer.selectedId());
    }

    @Test
    void ignoresReceipts() throws Exception {
        String body = "{\"event\":\"message.ack\",\"payload\":{\"ids\":[\"P1\"],\"receipt_type\":\"read\"}}";
        assertNull(GoWAWebhookEvent.parseAnswer(bytes(body)));
    }

    @Test
    void ignoresPlainMessagesWithoutAReply() throws Exception {
        String body = "{\"event\":\"message\",\"payload\":{\"id\":\"A3\",\"from\":\"49170@s.whatsapp.net\","
                + "\"body\":\"hello\"}}";
        assertNull(GoWAWebhookEvent.parseAnswer(bytes(body)));
    }

    @Test
    void ignoresOwnMessages() throws Exception {
        String body = WebhookSigner.answerBody("A4", "49170@s.whatsapp.net", "P4", "yes")
                .replace("\"is_from_me\":false", "\"is_from_me\":true");
        assertNull(GoWAWebhookEvent.parseAnswer(bytes(body)));
    }

    @Test
    void ignoresIncompleteEvents() throws Exception {
        assertNull(GoWAWebhookEvent.parseAnswer(bytes("{}")));
        assertNull(GoWAWebhookEvent.parseAnswer(bytes("{\"event\":\"message\"}")));
        assertNull(GoWAWebhookEvent.parseAnswer(bytes("{\"event\":\"message\",\"payload\":{}}")));
        assertNull(GoWAWebhookEvent.parseAnswer(bytes("null")));
    }

    @Test
    void rejectsBodiesThatAreNotJson() {
        assertThrows(GoWAWebhookException.class, () -> GoWAWebhookEvent.parseAnswer(bytes("not json")));
        assertThrows(GoWAWebhookException.class, () -> GoWAWebhookEvent.parseAnswer(bytes("{\"event\":")));
    }
}

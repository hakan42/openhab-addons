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

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

/**
 * The {@link GoWAWebhookEvent} reads the one kind of webhook delivery the binding cares about: the answer to a
 * button prompt. All other events are ignored.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
public final class GoWAWebhookEvent {

    private static final Gson GSON = new Gson();

    /**
     * An answer to a prompt.
     *
     * @param messageId the id of the answering message
     * @param from the JID of the sender
     * @param promptId the id of the prompt message that was answered
     * @param selectedId the id of the tapped button
     */
    public record Answer(String messageId, String from, String promptId, String selectedId) {
    }

    private GoWAWebhookEvent() {
    }

    /**
     * Extracts the answer from a webhook body.
     *
     * @return the answer, or null if the event is something else (an ack, a plain text message, an own message)
     * @throws GoWAWebhookException if the body is not valid JSON
     */
    public static @Nullable Answer parseAnswer(byte[] body) throws GoWAWebhookException {
        Envelope envelope;
        try {
            envelope = GSON.fromJson(new String(body, StandardCharsets.UTF_8), Envelope.class);
        } catch (JsonParseException e) {
            throw new GoWAWebhookException("Malformed webhook body", e);
        }
        Payload payload = envelope == null ? null : envelope.payload;
        if (envelope == null || !"message".equals(envelope.event) || payload == null || payload.isFromMe) {
            return null;
        }
        String selectedId = selectedId(payload);
        String promptId = payload.repliedToId;
        String from = payload.from;
        String messageId = payload.id;
        if (selectedId == null || promptId == null || from == null || messageId == null || selectedId.isBlank()
                || promptId.isBlank() || from.isBlank()) {
            return null;
        }
        return new Answer(messageId, from, promptId, selectedId);
    }

    private static @Nullable String selectedId(Payload payload) {
        InteractiveReply reply = payload.interactiveReply;
        if (reply != null && reply.id != null) {
            return reply.id;
        }
        Selection selection = payload.selection;
        return selection == null ? null : selection.selectedId;
    }

    private static class Envelope {
        public @Nullable String event;
        public @Nullable Payload payload;
    }

    private static class Payload {
        public @Nullable String id;
        public @Nullable String from;
        @SerializedName("is_from_me")
        public boolean isFromMe;
        @SerializedName("replied_to_id")
        public @Nullable String repliedToId;
        @SerializedName("interactive_reply")
        public @Nullable InteractiveReply interactiveReply;
        public @Nullable Selection selection;
    }

    private static class InteractiveReply {
        public @Nullable String id;
    }

    private static class Selection {
        @SerializedName("selected_id")
        public @Nullable String selectedId;
    }
}

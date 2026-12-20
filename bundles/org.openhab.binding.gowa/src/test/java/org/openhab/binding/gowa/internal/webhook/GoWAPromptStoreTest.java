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

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.openhab.binding.gowa.internal.webhook.GoWAPromptStore.Result;

/**
 * Tests {@link GoWAPromptStore} with a fake clock.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
class GoWAPromptStoreTest {

    private static final long SECOND = 1_000_000_000L;

    private final AtomicLong clock = new AtomicLong(100 * SECOND);
    private final GoWAPromptStore store = new GoWAPromptStore(600, clock::get);

    @Test
    void acceptsTheRecipientsAnswerOnce() {
        store.register("P1", "491701234567", List.of("yes", "no"));

        assertEquals(Result.ACCEPTED, store.answer("P1", "491701234567@s.whatsapp.net", "yes"));
        assertEquals(Result.UNKNOWN_PROMPT, store.answer("P1", "491701234567@s.whatsapp.net", "yes"),
                "a prompt is answered only once");
    }

    @Test
    void recipientAndSenderMayUseDifferentForms() {
        store.register("P1", "+49 170", List.of("yes"));
        store.register("P2", "49170@s.whatsapp.net", List.of("yes"));
        store.register("P3", "49170", List.of("yes"));

        assertEquals(Result.ACCEPTED, store.answer("P2", "49170:12@s.whatsapp.net", "yes"));
        assertEquals(Result.ACCEPTED, store.answer("P3", "+49170", "yes"));
        assertEquals(Result.WRONG_SENDER, store.answer("P1", "49170@s.whatsapp.net", "yes"),
                "a space is not part of a number");
    }

    @Test
    void refusesAnotherSender() {
        store.register("P1", "491701234567", List.of("yes"));
        assertEquals(Result.WRONG_SENDER, store.answer("P1", "491709999999@s.whatsapp.net", "yes"));
        assertEquals(Result.ACCEPTED, store.answer("P1", "491701234567@s.whatsapp.net", "yes"),
                "the prompt is still open");
    }

    @Test
    void refusesAnUnknownPrompt() {
        store.register("P1", "491701234567", List.of("yes"));
        assertEquals(Result.UNKNOWN_PROMPT, store.answer("other", "491701234567@s.whatsapp.net", "yes"));
    }

    @Test
    void refusesAButtonThatWasNotOffered() {
        store.register("P1", "491701234567", List.of("yes", "no"));
        assertEquals(Result.UNKNOWN_BUTTON, store.answer("P1", "491701234567@s.whatsapp.net", "maybe"));
    }

    @Test
    void refusesAnExpiredPrompt() {
        store.register("P1", "491701234567", List.of("yes"));
        clock.addAndGet(601 * SECOND);
        assertEquals(Result.UNKNOWN_PROMPT, store.answer("P1", "491701234567@s.whatsapp.net", "yes"));
    }

    @Test
    void acceptsAPromptJustBeforeItExpires() {
        store.register("P1", "491701234567", List.of("yes"));
        clock.addAndGet(599 * SECOND);
        assertEquals(Result.ACCEPTED, store.answer("P1", "491701234567@s.whatsapp.net", "yes"));
    }

    @Test
    void keepsOnlyTheNewestPrompts() {
        for (int i = 0; i < GoWAPromptStore.MAX_PROMPTS + 5; i++) {
            store.register("P" + i, "491701234567", List.of("yes"));
        }
        assertEquals(Result.UNKNOWN_PROMPT, store.answer("P0", "491701234567", "yes"), "the oldest prompt was dropped");
        assertEquals(Result.ACCEPTED, store.answer("P" + (GoWAPromptStore.MAX_PROMPTS + 4), "491701234567", "yes"));
    }
}

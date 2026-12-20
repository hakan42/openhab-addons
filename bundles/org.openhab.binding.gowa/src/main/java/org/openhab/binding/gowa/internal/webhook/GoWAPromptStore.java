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

import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * The {@link GoWAPromptStore} remembers the prompts that were sent and still wait for an answer. An answer is
 * accepted only once, from the person the prompt was sent to, for one of the offered buttons, and before the
 * prompt expires.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
public class GoWAPromptStore {

    static final int MAX_PROMPTS = 1000;

    /** What became of an answer. */
    public enum Result {
        ACCEPTED,
        UNKNOWN_PROMPT,
        WRONG_SENDER,
        UNKNOWN_BUTTON
    }

    private record Prompt(String recipient, Set<String> buttonIds, long expiresAtNanos) {
    }

    private final long timeoutNanos;
    private final LongSupplier nanoTime;
    // oldest first; with one fixed timeout, insertion order is also expiry order
    private final Map<String, Prompt> prompts = new LinkedHashMap<>();

    public GoWAPromptStore(long timeoutSeconds) {
        this(timeoutSeconds, System::nanoTime);
    }

    GoWAPromptStore(long timeoutSeconds, LongSupplier nanoTime) {
        this.timeoutNanos = Math.max(1, timeoutSeconds) * 1_000_000_000L;
        this.nanoTime = nanoTime;
    }

    /**
     * Remembers a prompt that was sent.
     *
     * @param messageId the id of the prompt message returned by the gateway
     * @param recipient the phone number or JID the prompt was sent to
     * @param buttonIds the ids of the offered buttons
     */
    public synchronized void register(String messageId, String recipient, Collection<String> buttonIds) {
        long now = nanoTime.getAsLong();
        purge(now);
        prompts.put(messageId, new Prompt(normalize(recipient), Set.copyOf(buttonIds), now + timeoutNanos));
        while (prompts.size() > MAX_PROMPTS) {
            Iterator<String> oldest = prompts.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
    }

    /**
     * Matches an answer against the open prompts and consumes the prompt if it fits.
     *
     * @return {@link Result#ACCEPTED} if the answer belongs to an open prompt and comes from its recipient, else why
     *         it was refused
     */
    public synchronized Result answer(String promptId, String from, String selectedId) {
        purge(nanoTime.getAsLong());
        Prompt prompt = prompts.get(promptId);
        if (prompt == null) {
            return Result.UNKNOWN_PROMPT;
        }
        if (!prompt.recipient().equals(normalize(from))) {
            return Result.WRONG_SENDER;
        }
        if (!prompt.buttonIds().contains(selectedId)) {
            return Result.UNKNOWN_BUTTON;
        }
        prompts.remove(promptId);
        return Result.ACCEPTED;
    }

    /**
     * Reduces a phone number or JID to its user part, so {@code 4917…}, {@code +4917…} and
     * {@code 4917…:12@s.whatsapp.net} agree.
     */
    static String normalize(String phoneOrJid) {
        String user = phoneOrJid.trim();
        int at = user.indexOf('@');
        if (at >= 0) {
            user = user.substring(0, at);
        }
        int colon = user.indexOf(':');
        if (colon >= 0) {
            user = user.substring(0, colon);
        }
        return user.startsWith("+") ? user.substring(1) : user;
    }

    private void purge(long now) {
        prompts.values().removeIf(p -> p.expiresAtNanos() - now <= 0);
    }
}

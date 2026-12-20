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

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * A {@link GoWAWebhookReceiver} takes the webhook deliveries addressed to one Thing.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
public interface GoWAWebhookReceiver {

    /**
     * Handles one delivery.
     *
     * @param body the raw request body
     * @param timestamp the value of the {@code X-Webhook-Timestamp} header
     * @param signature the value of the {@code X-Webhook-Signature-256} header
     * @return the HTTP status to answer with
     */
    int receive(byte[] body, @Nullable String timestamp, @Nullable String signature);
}

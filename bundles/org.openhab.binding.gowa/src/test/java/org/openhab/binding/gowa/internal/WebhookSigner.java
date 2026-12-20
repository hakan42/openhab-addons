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
package org.openhab.binding.gowa.internal;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * Signs webhook bodies the way the gateway does, for tests.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
public final class WebhookSigner {

    private WebhookSigner() {
    }

    public static String sign(String secret, String timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            mac.update(body);
            return "sha256=" + HexFormat.of().formatHex(mac.doFinal());
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A delivery of the answer to a prompt, as the gateway sends it when a button is tapped. */
    public static String answerBody(String answerId, String from, String promptId, String buttonId) {
        return "{\"event\":\"message\",\"device_id\":\"alerts\",\"payload\":{\"id\":\"" + answerId + "\",\"chat_id\":\""
                + from + "\",\"from\":\"" + from + "\",\"is_from_me\":false,\"body\":\"" + buttonId
                + "\",\"replied_to_id\":\"" + promptId + "\",\"interactive_reply\":{\"id\":\"" + buttonId
                + "\",\"kind\":\"template_button\",\"title\":\"" + buttonId
                + "\"},\"selection\":{\"kind\":\"template\"," + "\"text\":\"" + buttonId + "\",\"selected_id\":\""
                + buttonId + "\"}}}";
    }
}

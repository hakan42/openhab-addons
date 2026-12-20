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

import static org.openhab.binding.gowa.internal.GoWABindingConstants.WEBHOOK_PATH;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.servlet.whiteboard.propertytypes.HttpWhiteboardServletName;
import org.osgi.service.servlet.whiteboard.propertytypes.HttpWhiteboardServletPattern;

import jakarta.servlet.Servlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The {@link GoWAWebhookServlet} receives the webhook deliveries of a GoWA gateway and hands each one to the
 * Thing named in the last part of the path. It does no authentication itself: every delivery has to carry a valid
 * signature, which the receiving Thing checks.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
@HttpWhiteboardServletName(WEBHOOK_PATH)
@HttpWhiteboardServletPattern(WEBHOOK_PATH + "/*")
@Component(service = { Servlet.class, GoWAWebhookServlet.class })
public class GoWAWebhookServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final int MAX_BODY_BYTES = 256 * 1024;

    private final Map<String, GoWAWebhookReceiver> receivers = new ConcurrentHashMap<>();

    public void register(String thingId, GoWAWebhookReceiver receiver) {
        receivers.put(thingId, receiver);
    }

    public void unregister(String thingId, GoWAWebhookReceiver receiver) {
        receivers.remove(thingId, receiver);
    }

    @Override
    protected void doPost(@Nullable HttpServletRequest request, @Nullable HttpServletResponse response)
            throws IOException {
        if (request == null || response == null) {
            return;
        }
        String thingId = thingId(request.getPathInfo());
        GoWAWebhookReceiver receiver = thingId == null ? null : receivers.get(thingId);
        if (receiver == null) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return;
        }
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return;
        }
        response.setStatus(receiver.receive(body, request.getHeader("X-Webhook-Timestamp"),
                request.getHeader("X-Webhook-Signature-256")));
    }

    private static @Nullable String thingId(@Nullable String pathInfo) {
        if (pathInfo == null || pathInfo.length() < 2 || !pathInfo.startsWith("/") || pathInfo.indexOf('/', 1) >= 0) {
            return null;
        }
        return pathInfo.substring(1);
    }
}

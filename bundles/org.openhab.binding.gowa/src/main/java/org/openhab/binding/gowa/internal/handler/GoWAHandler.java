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

import static org.openhab.binding.gowa.internal.GoWABindingConstants.*;

import java.net.URI;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.http.HttpStatus;
import org.openhab.binding.gowa.internal.GoWAConfiguration;
import org.openhab.binding.gowa.internal.action.GoWAActions;
import org.openhab.binding.gowa.internal.api.GoWAApiClient;
import org.openhab.binding.gowa.internal.api.GoWAApiException;
import org.openhab.binding.gowa.internal.api.GoWADeviceStatus;
import org.openhab.binding.gowa.internal.api.GoWADto;
import org.openhab.binding.gowa.internal.api.GoWASendRateLimiter;
import org.openhab.binding.gowa.internal.webhook.GoWAPromptStore;
import org.openhab.binding.gowa.internal.webhook.GoWAWebhookEvent;
import org.openhab.binding.gowa.internal.webhook.GoWAWebhookException;
import org.openhab.binding.gowa.internal.webhook.GoWAWebhookReceiver;
import org.openhab.binding.gowa.internal.webhook.GoWAWebhookServlet;
import org.openhab.binding.gowa.internal.webhook.GoWAWebhookVerifier;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.binding.BaseThingHandler;
import org.openhab.core.thing.binding.ThingHandlerService;
import org.openhab.core.types.Command;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link GoWAHandler} represents one GoWA gateway device. It watches the
 * device's connection state and sends messages on behalf of rule actions.
 *
 * @author Hakan Tandogan - Initial contribution
 */
@NonNullByDefault
public class GoWAHandler extends BaseThingHandler implements GoWAWebhookReceiver {

    private static final long DEFAULT_PAUSE_SECONDS = 60;

    private final Logger logger = LoggerFactory.getLogger(GoWAHandler.class);

    private final HttpClient httpClient;
    private final GoWAWebhookServlet webhookServlet;

    private GoWAConfiguration config = new GoWAConfiguration();
    private volatile @Nullable GoWAApiClient apiClient;
    private volatile @Nullable ScheduledFuture<?> pollJob;
    private volatile GoWASendRateLimiter limiter = new GoWASendRateLimiter(0);
    private volatile @Nullable GoWAPromptStore prompts;

    public GoWAHandler(Thing thing, HttpClient httpClient, GoWAWebhookServlet webhookServlet) {
        super(thing);
        this.httpClient = httpClient;
        this.webhookServlet = webhookServlet;
    }

    @Override
    public Collection<Class<? extends ThingHandlerService>> getServices() {
        return List.of(GoWAActions.class);
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        // the only channel is a trigger channel, which takes no commands
    }

    @Override
    public void initialize() {
        config = getConfigAs(GoWAConfiguration.class);
        if (config.baseUrl.isBlank() || config.username.isBlank() || config.password.isBlank()
                || config.deviceId.isBlank()) {
            updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, "@text/offline.conf-error-missing-parameters");
            return;
        }
        if (!isHttpUrl(config.baseUrl)) {
            updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, "@text/offline.conf-error-invalid-url");
            return;
        }
        limiter = new GoWASendRateLimiter(config.minSendInterval);
        apiClient = new GoWAApiClient(httpClient, config.baseUrl, config.username, config.password, config.deviceId);
        if (!config.webhookSecret.isBlank()) {
            prompts = new GoWAPromptStore(Math.max(config.promptTimeout, 1) * 60L);
            webhookServlet.register(getThing().getUID().getId(), this);
        }
        updateStatus(ThingStatus.UNKNOWN);
        pollJob = scheduler.scheduleWithFixedDelay(this::poll, 0, Math.max(config.refreshInterval, 10),
                TimeUnit.SECONDS);
    }

    private static boolean isHttpUrl(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            return uri.getHost() != null && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public void dispose() {
        ScheduledFuture<?> job = pollJob;
        if (job != null) {
            job.cancel(true);
            pollJob = null;
        }
        webhookServlet.unregister(getThing().getUID().getId(), this);
        prompts = null;
        apiClient = null;
    }

    private void poll() {
        GoWAApiClient client = apiClient;
        if (client == null) {
            return;
        }
        try {
            GoWADeviceStatus status = client.getDeviceStatus();
            if (status.loggedIn() && status.connected()) {
                updateStatus(ThingStatus.ONLINE);
            } else if (status.loggedIn()) {
                updateStatus(ThingStatusDetail.COMMUNICATION_ERROR, "@text/offline.device-not-connected");
            } else {
                updateStatus(ThingStatusDetail.AUTHORIZATION_PENDING, "@text/offline.device-not-logged-in");
            }
        } catch (GoWAApiException e) {
            handleFailure(e);
        } catch (RuntimeException e) {
            // keep the scheduled check alive after an unexpected failure
            logger.debug("Unexpected error while checking the device state", e);
            updateStatus(ThingStatusDetail.COMMUNICATION_ERROR, communicationError(String.valueOf(e.getMessage())));
        }
    }

    private void handleFailure(GoWAApiException e) {
        switch (e.getKind()) {
            case AUTHENTICATION ->
                updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, "@text/offline.conf-error-credentials");
            case COMMUNICATION, RATE_LIMITED, PAUSED, REQUEST ->
                updateStatus(ThingStatusDetail.COMMUNICATION_ERROR, communicationError(e.getMessage()));
        }
    }

    private static String communicationError(@Nullable String detail) {
        String safe = String.valueOf(detail).replace("\\", "\\\\").replace("\"", "\\\"");
        return "@text/offline.communication-error [ \"" + safe + "\" ]";
    }

    /**
     * Sends a text message.
     *
     * @return the id of the sent message, or null if sending failed
     */
    public @Nullable String sendMessage(@Nullable String recipient, String text) {
        GoWAApiClient client = apiClient;
        String to = resolveRecipient(recipient);
        if (client == null || to == null) {
            return null;
        }
        try {
            limiter.acquire();
            return client.sendMessage(to, text);
        } catch (GoWAApiException e) {
            return sendFailed("message", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /**
     * Sends a message with quick-reply buttons. A button is written as {@code id=Label}, or as the label alone, which
     * then is also the id. The id is what the decision channel reports.
     *
     * @return the id of the sent message, or null if sending failed
     */
    public @Nullable String sendPrompt(@Nullable String recipient, String text, List<String> buttons) {
        GoWAApiClient client = apiClient;
        String to = resolveRecipient(recipient);
        if (client == null || to == null) {
            return null;
        }
        List<GoWADto.Button> quickReplies = buttons.stream().map(GoWAHandler::quickReply).toList();
        List<String> ids = quickReplies.stream().map(b -> b.params().id()).toList();
        if (ids.stream().distinct().count() < ids.size()) {
            logger.warn("Could not send prompt: two buttons have the same id");
            return null;
        }
        try {
            limiter.acquire();
            String messageId = client.sendPrompt(to, text, quickReplies);
            GoWAPromptStore store = prompts;
            if (store != null) {
                store.register(messageId, to, ids);
                if (to.endsWith("@g.us")) {
                    // a tap comes from a member's own number, which never matches the group
                    logger.warn("The prompt was sent to a group; answers are only accepted in one-to-one chats");
                }
            }
            return messageId;
        } catch (GoWAApiException e) {
            return sendFailed("prompt", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static GoWADto.Button quickReply(String button) {
        int separator = button.indexOf('=');
        if (separator < 0) {
            return GoWADto.Button.quickReply(button, button);
        }
        return GoWADto.Button.quickReply(button.substring(0, separator).strip(),
                button.substring(separator + 1).strip());
    }

    @Override
    public int receive(byte[] body, @Nullable String timestamp, @Nullable String signature) {
        GoWAPromptStore store = prompts;
        if (store == null || config.webhookSecret.isBlank()) {
            return HttpStatus.NOT_FOUND_404;
        }
        if (!GoWAWebhookVerifier.verify(config.webhookSecret, timestamp, signature, body,
                Instant.now().getEpochSecond())) {
            logger.debug("Refused a webhook delivery with a missing, wrong or outdated signature");
            return HttpStatus.UNAUTHORIZED_401;
        }
        GoWAWebhookEvent.Answer answer;
        try {
            answer = GoWAWebhookEvent.parseAnswer(body);
        } catch (GoWAWebhookException e) {
            logger.debug("Refused a webhook delivery: {}", e.getMessage());
            return HttpStatus.BAD_REQUEST_400;
        }
        if (answer != null) {
            handleAnswer(store, answer);
        }
        // every valid delivery is acknowledged, so the gateway does not retry events that are of no interest
        return HttpStatus.OK_200;
    }

    private void handleAnswer(GoWAPromptStore store, GoWAWebhookEvent.Answer answer) {
        switch (store.answer(answer.promptId(), answer.from(), answer.selectedId())) {
            case ACCEPTED -> triggerChannel(CHANNEL_DECISION, answer.selectedId());
            // also the normal case for a second tap, an expired prompt or one sent before a restart
            case UNKNOWN_PROMPT -> logger.debug("Ignored a button tap: no open prompt {}", answer.promptId());
            case WRONG_SENDER -> logger.info("Ignored a button tap on prompt {}: {}", answer.promptId(),
                    answer.from().endsWith("@lid")
                            ? "the gateway could not translate the sender's LID to a phone number"
                            : "the sender is not the recipient of the prompt");
            case UNKNOWN_BUTTON ->
                logger.info("Ignored a button tap on prompt {}: the button was not offered", answer.promptId());
        }
    }

    private @Nullable String sendFailed(String what, GoWAApiException e) {
        switch (e.getKind()) {
            case RATE_LIMITED -> {
                limiter.blockFor(e.getRetryAfterSeconds() > 0 ? e.getRetryAfterSeconds() : DEFAULT_PAUSE_SECONDS);
                logger.warn("Could not send {}: {}", what, e.getMessage());
            }
            case REQUEST -> logger.warn("Could not send {}: {}", what, e.getMessage());
            case AUTHENTICATION, COMMUNICATION -> {
                // an unreachable gateway or rejected credentials are shown as the Thing status
                handleFailure(e);
                logger.debug("Could not send {}: {}", what, e.getMessage());
            }
            case PAUSED -> logger.debug("Could not send {}: {}", what, e.getMessage());
        }
        return null;
    }

    private @Nullable String resolveRecipient(@Nullable String recipient) {
        String to = recipient == null || recipient.isBlank() ? config.defaultRecipient : recipient;
        if (to.isBlank()) {
            logger.warn("No recipient given and no default recipient configured");
            return null;
        }
        return to;
    }
}

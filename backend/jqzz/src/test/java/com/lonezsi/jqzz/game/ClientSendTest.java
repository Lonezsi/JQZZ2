package com.lonezsi.jqzz.game;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import com.lonezsi.jqzz.config.WebSocketConfig.AppOnlySend;

/** A socket client may SEND only to /app/...; /topic/... is the server's to publish on. */
class ClientSendTest {

    private final AppOnlySend gate = new AppOnlySend();

    private static Message<byte[]> frame(StompCommand command, String destination) {
        StompHeaderAccessor a = StompHeaderAccessor.create(command);
        if (destination != null) a.setDestination(destination);
        a.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], a.getMessageHeaders());
    }

    @Test
    void aSendToATopicIsDropped() {
        assertThat(gate.preSend(frame(StompCommand.SEND, "/topic/play/ABCDE"), null)).isNull();
        assertThat(gate.preSend(frame(StompCommand.SEND, "/topic/users"), null)).isNull();
        assertThat(gate.preSend(frame(StompCommand.SEND, "/appx/play"), null)).isNull();
    }

    @Test
    void aSendWithNoDestinationIsDropped() {
        assertThat(gate.preSend(frame(StompCommand.SEND, null), null)).isNull();
    }

    @Test
    void aSendToAnAppDestinationPasses() {
        Message<byte[]> m = frame(StompCommand.SEND, "/app/play/ABCDE/doodle");
        assertThat(gate.preSend(m, null)).isSameAs(m);
    }

    @Test
    void otherCommandsAreLeftAlone() {
        Message<byte[]> subscribe = frame(StompCommand.SUBSCRIBE, "/topic/play/ABCDE");
        Message<byte[]> connect = frame(StompCommand.CONNECT, null);
        assertThat(gate.preSend(subscribe, null)).isSameAs(subscribe);
        assertThat(gate.preSend(connect, null)).isSameAs(connect);
    }
}

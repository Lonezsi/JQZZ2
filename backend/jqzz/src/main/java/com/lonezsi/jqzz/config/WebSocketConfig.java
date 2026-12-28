package com.lonezsi.jqzz.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /** the site's own address, and localhost for development */
    @org.springframework.beans.factory.annotation.Value("${jqzz.ws.origins:https://jriter.dikdik-kettle.ts.net,http://localhost:*,http://127.0.0.1:*}")
    private String[] origins;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic");
        config.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new AppOnlySend());
    }

    /** a client may SEND only to /app/...; /topic/... is the server's to publish on, never a client's */
    public static final class AppOnlySend implements ChannelInterceptor {
        @Override
        public Message<?> preSend(Message<?> message, MessageChannel channel) {
            StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
            if (StompCommand.SEND.equals(accessor.getCommand())) {
                String destination = accessor.getDestination();
                if (destination == null || !destination.startsWith("/app/")) return null;
            }
            return message;
        }
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(origins)
                .addInterceptors(new KeyHandshake()).withSockJS();
    }

    /** the key cookie of the page that opens the socket says who it is: the page never holds the key */
    static final class KeyHandshake implements org.springframework.web.socket.server.HandshakeInterceptor {
        @Override
        public boolean beforeHandshake(org.springframework.http.server.ServerHttpRequest request,
                org.springframework.http.server.ServerHttpResponse response,
                org.springframework.web.socket.WebSocketHandler handler, java.util.Map<String, Object> attributes) {
            if (request instanceof org.springframework.http.server.ServletServerHttpRequest servlet) {
                String key = LoginKeyFilter.keyOf(servlet.getServletRequest());
                if (key != null && !key.isBlank()) attributes.put("loginKey", key);
            }
            return true;
        }

        @Override
        public void afterHandshake(org.springframework.http.server.ServerHttpRequest request,
                org.springframework.http.server.ServerHttpResponse response,
                org.springframework.web.socket.WebSocketHandler handler, Exception exception) {
        }
    }
}
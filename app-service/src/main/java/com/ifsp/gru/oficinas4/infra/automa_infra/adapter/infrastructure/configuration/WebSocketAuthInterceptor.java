package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.infrastructure.configuration;

import com.ifsp.gru.oficinas4.infra.automa_infra.Configuration.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Collections;


@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;


    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {

            String authHeader = accessor.getFirstNativeHeader("Authorization");

            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                try {
                    String jwt = authHeader.substring(7);

                    // Valida o token
                    if (!jwtService.isTokenExpired(jwt)) {
                        String userEmail = jwtService.extractUsername(jwt);
                        Long userId = jwtService.extractUserId(jwt);

                        log.debug("Conexão WebSocket autenticada para o usuário {}", userId);

                        Authentication auth = new UsernamePasswordAuthenticationToken(
                                userId,
                                null,
                                Collections.emptyList()
                        );

                        accessor.setUser(auth);

                    } else {
                        throw new IllegalArgumentException("Token expirado");
                    }
                } catch (Exception e) {
                    log.warn("Conexão WebSocket recusada: {}", e.getMessage());
                    throw new IllegalArgumentException("Token inválido ou expirado");
                }
            } else {
                throw new IllegalArgumentException("Token não fornecido ou inválido");
            }
        }

        return message;
    }
}
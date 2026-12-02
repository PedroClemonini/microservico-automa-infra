package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.application.dto;

/** Bilhete para abrir GET /terminal/ws?ticket=... (uso único, vale expiresIn segundos). */
public record TerminalTicketResponse(String ticket, int expiresIn, String user, String host) {
}

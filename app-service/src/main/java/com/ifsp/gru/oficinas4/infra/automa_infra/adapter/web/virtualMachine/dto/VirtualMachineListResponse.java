package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.virtualMachine.dto;

import java.util.List;

/** scope: OWN (VMs das aplicações do usuário) ou ALL (administrador: todas as VMs geridas pelo sistema). */
public record VirtualMachineListResponse(String scope, List<VirtualMachineResponse> items) {}

package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Placa de rede das VMs criadas (prefixo proxmox.network). */
@Component
@ConfigurationProperties(prefix = "proxmox.network")
@Getter
@Setter
public class ProxmoxNetworkConfig {

    /** Bridge do Proxmox onde a placa é ligada. */
    private String bridge = "vmbr1";

    /** Tag de VLAN (802.1Q) da placa; 0 = sem tag. */
    private int vlanId = 200;
}

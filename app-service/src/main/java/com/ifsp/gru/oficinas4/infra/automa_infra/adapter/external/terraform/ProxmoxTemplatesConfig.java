package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.OperatingSystem;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** VMID dos templates do Proxmox usados para clonar cada sistema operacional (prefixo proxmox.templates). */
@Component
@ConfigurationProperties(prefix = "proxmox.templates")
@Getter
@Setter
public class ProxmoxTemplatesConfig {

    private int ubuntu = 9002;
    private int debian = 9001;

    public int templateFor(OperatingSystem os) {
        return switch (OperatingSystem.orDefault(os)) {
            case UBUNTU -> ubuntu;
            case DEBIAN -> debian;
        };
    }
}

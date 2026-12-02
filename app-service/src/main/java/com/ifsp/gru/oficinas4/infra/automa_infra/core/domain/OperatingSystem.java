package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

/**
 * Sistema operacional da VM. Cada valor corresponde a um template no Proxmox
 * (o VMID do template vem da configuração, ver ProxmoxTemplatesConfig).
 */
public enum OperatingSystem {
    UBUNTU,
    DEBIAN;

    /** Aplicações criadas antes da escolha de SO existir usavam o template Debian. */
    public static final OperatingSystem LEGACY_DEFAULT = DEBIAN;

    public static OperatingSystem orDefault(OperatingSystem os) {
        return os == null ? LEGACY_DEFAULT : os;
    }
}

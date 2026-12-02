package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VmSize;

public record SizeDto(int cpuCores, int memoryMb, int diskGb) {
    public static SizeDto from(VmSize s) {
        return s == null ? null : new SizeDto(s.cpuCores(), s.memoryMb(), s.diskGb());
    }
}

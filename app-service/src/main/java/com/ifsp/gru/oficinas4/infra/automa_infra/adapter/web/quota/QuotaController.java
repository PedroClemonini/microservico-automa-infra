package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto.MyQuotaResponse;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto.QuotaOverviewResponse;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto.QuotaRequest;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto.SizeDto;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VmSize;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.quota.ResourceQuotaRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.quota.ResourceQuotaService;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.UnauthorizedException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Cotas de recursos: a do próprio usuário e a administração das cotas de todos. */
@RestController
@RequiredArgsConstructor
public class QuotaController {

    private final ResourceQuotaService quotaService;
    private final ResourceQuotaRepositoryPort quotaRepository;
    private final AccessPolicy accessPolicy;

    @GetMapping("/api/me/quota")
    public ResponseEntity<MyQuotaResponse> mine(Authentication authentication) {
        Long userId = userId(authentication);
        SizeDto used = SizeDto.from(quotaService.usageOf(userId));
        if (accessPolicy.isAdmin()) {
            return ResponseEntity.ok(new MyQuotaResponse(true, null, used, false));
        }
        boolean custom = quotaRepository.findByUserId(userId).isPresent();
        return ResponseEntity.ok(new MyQuotaResponse(false, SizeDto.from(quotaService.limitFor(userId)), used, custom));
    }

    @GetMapping("/api/admin/quotas")
    public ResponseEntity<QuotaOverviewResponse> overview() {
        var users = quotaService.overview().stream()
                .map(u -> new QuotaOverviewResponse.UserQuotaDto(u.userId(), u.ownerName(), u.ownerEmail(),
                        SizeDto.from(u.limit()), u.custom(), SizeDto.from(u.used()), u.applications()))
                .toList();
        return ResponseEntity.ok(new QuotaOverviewResponse(SizeDto.from(quotaService.defaultQuota()), users));
    }

    @PutMapping("/api/admin/quotas/{userId}")
    public ResponseEntity<SizeDto> set(@PathVariable Long userId, @RequestBody @Valid QuotaRequest request) {
        var saved = quotaService.setQuota(userId, new VmSize(request.cpuCores(), request.memoryMb(), request.diskGb()));
        return ResponseEntity.ok(SizeDto.from(saved.limit()));
    }

    /** Volta o usuário para a cota padrão. */
    @DeleteMapping("/api/admin/quotas/{userId}")
    public ResponseEntity<Void> reset(@PathVariable Long userId) {
        quotaService.resetQuota(userId);
        return ResponseEntity.noContent().build();
    }

    private static Long userId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Long userId)) {
            throw new UnauthorizedException("Usuário não autenticado.");
        }
        return userId;
    }
}

package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.quota;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ResourceQuota;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VmSize;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.quota.ResourceQuotaRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Cota de recursos por usuário: a soma de CPU, memória e disco de TODAS as aplicações dele
 * (cada aplicação reserva o tamanho da VM, com ou sem deploy).
 *
 * - Sem cota própria, vale o padrão (app.quota.default-*).
 * - Administradores não têm cota e, ao agir, não são barrados por ela (podem passar da cota de um usuário).
 * - Se o admin reduzir a cota abaixo do uso, o usuário só consegue diminuir recursos até se ajustar,
 *   e o deploy fica bloqueado enquanto o total passar do limite.
 */
@Service
public class ResourceQuotaService {

    private final ApplicationRepositoryPort applicationRepository;
    private final ResourceQuotaRepositoryPort quotaRepository;
    private final AccessPolicy accessPolicy;
    private final VmSize defaultQuota;

    public ResourceQuotaService(ApplicationRepositoryPort applicationRepository,
                                ResourceQuotaRepositoryPort quotaRepository,
                                AccessPolicy accessPolicy,
                                @Value("${app.quota.default-cpu-cores:8}") int defaultCpu,
                                @Value("${app.quota.default-memory-mb:16384}") int defaultMemoryMb,
                                @Value("${app.quota.default-disk-gb:200}") int defaultDiskGb) {
        this.applicationRepository = applicationRepository;
        this.quotaRepository = quotaRepository;
        this.accessPolicy = accessPolicy;
        this.defaultQuota = new VmSize(defaultCpu, defaultMemoryMb, defaultDiskGb);
    }

    public VmSize defaultQuota() {
        return defaultQuota;
    }

    public VmSize limitFor(Long userId) {
        return quotaRepository.findByUserId(userId).map(ResourceQuota::limit).orElse(defaultQuota);
    }

    public VmSize usageOf(Long userId) {
        return sum(applicationRepository.listByOwner(userId), null);
    }

    public static VmSize sum(List<Application> apps, Long exceptApplicationId) {
        VmSize total = VmSize.ZERO;
        for (Application app : apps) {
            if (exceptApplicationId == null || !exceptApplicationId.equals(app.getId())) {
                total = total.plus(app.vmSize());
            }
        }
        return total;
    }

    /**
     * Confere se o dono pode reservar {@code newSize} para a aplicação (nova: {@code previous} nulo).
     * Só barra o que AUMENTA: com a cota já estourada, o usuário ainda pode editar outros campos ou reduzir.
     */
    public void checkAllocation(Long ownerId, Long applicationId, VmSize newSize, VmSize previous) {
        if (accessPolicy.isAdmin()) {
            return;
        }
        VmSize others = sum(applicationRepository.listByOwner(ownerId), applicationId);
        VmSize total = others.plus(newSize);
        VmSize limit = limitFor(ownerId);
        VmSize before = previous != null ? previous : VmSize.ZERO;

        List<String> problems = new ArrayList<>();
        if (total.cpuCores() > limit.cpuCores() && newSize.cpuCores() > before.cpuCores()) {
            problems.add("CPU: " + total.cpuCores() + " de " + limit.cpuCores() + " vCPUs");
        }
        if (total.memoryMb() > limit.memoryMb() && newSize.memoryMb() > before.memoryMb()) {
            problems.add("memória: " + gb(total.memoryMb()) + " de " + gb(limit.memoryMb()) + " GB");
        }
        if (total.diskGb() > limit.diskGb() && newSize.diskGb() > before.diskGb()) {
            problems.add("disco: " + total.diskGb() + " de " + limit.diskGb() + " GB");
        }
        if (!problems.isEmpty()) {
            throw new BusinessException("Passaria da sua cota de recursos (" + String.join("; ", problems)
                    + "). Reduza esta ou outras aplicações, ou peça mais cota a um administrador.");
        }
    }

    /** Antes do deploy: o total reservado pelo dono precisa caber na cota atual. */
    public void checkWithinQuota(Long ownerId) {
        if (accessPolicy.isAdmin()) {
            return;
        }
        VmSize used = usageOf(ownerId);
        VmSize limit = limitFor(ownerId);
        if (used.cpuCores() > limit.cpuCores() || used.memoryMb() > limit.memoryMb() || used.diskGb() > limit.diskGb()) {
            throw new BusinessException("Suas aplicações reservam mais recursos do que a sua cota permite ("
                    + used.cpuCores() + "/" + limit.cpuCores() + " vCPUs, "
                    + gb(used.memoryMb()) + "/" + gb(limit.memoryMb()) + " GB de memória, "
                    + used.diskGb() + "/" + limit.diskGb() + " GB de disco). Reduza ou remova aplicações antes do deploy.");
        }
    }

    private static String gb(int mb) {
        return mb % 1024 == 0 ? String.valueOf(mb / 1024) : String.format("%.1f", mb / 1024.0);
    }

    // ===== Administração =====

    public record UserQuota(Long userId, String ownerName, String ownerEmail, VmSize limit, boolean custom,
                            VmSize used, int applications) {
    }

    /** Usuários com aplicações ou cota própria, com o uso atual. */
    public List<UserQuota> overview() {
        accessPolicy.requireAdmin("ver as cotas dos usuários");
        List<Application> apps = applicationRepository.listAll();
        java.util.Map<Long, ResourceQuota> quotas = new java.util.HashMap<>();
        quotaRepository.findAll().forEach(q -> quotas.put(q.getUserId(), q));

        java.util.Set<Long> userIds = new java.util.TreeSet<>(quotas.keySet());
        apps.stream().map(Application::getCreatedById).filter(Objects::nonNull).forEach(userIds::add);

        List<UserQuota> result = new ArrayList<>();
        for (Long userId : userIds) {
            List<Application> owned = apps.stream().filter(a -> userId.equals(a.getCreatedById())).toList();
            Application any = owned.isEmpty() ? null : owned.get(owned.size() - 1);
            ResourceQuota custom = quotas.get(userId);
            result.add(new UserQuota(userId,
                    any != null ? any.getCreatedByName() : null,
                    any != null ? any.getCreatedByEmail() : null,
                    custom != null ? custom.limit() : defaultQuota,
                    custom != null,
                    sum(owned, null),
                    owned.size()));
        }
        return result;
    }

    public ResourceQuota setQuota(Long userId, VmSize limit) {
        accessPolicy.requireAdmin("definir cotas");
        if (limit.cpuCores() < 0 || limit.memoryMb() < 0 || limit.diskGb() < 0) {
            throw new BusinessException("A cota não pode ser negativa.");
        }
        return quotaRepository.save(new ResourceQuota(userId, limit.cpuCores(), limit.memoryMb(), limit.diskGb(),
                java.time.LocalDateTime.now()));
    }

    public void resetQuota(Long userId) {
        accessPolicy.requireAdmin("definir cotas");
        if (quotaRepository.findByUserId(userId).isPresent()) {
            quotaRepository.deleteByUserId(userId);
        }
    }
}

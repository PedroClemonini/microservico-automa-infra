package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Hostnames;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.SshPublicKeys;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VmSize;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.quota.ResourceQuotaService;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class UpdateApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;
    private final ResourceQuotaService quotaService;

    @Transactional
    public Application execute(Long id, Application incomingData, Long requestingUserId) {
        Application existingApp = ApplicationAccess.findAccessible(applicationRepository, accessPolicy, id, requestingUserId, "editar");

        if (ApplicationStatus.isBusy(existingApp.getStatus())) {
            throw new BusinessException("Aguarde a operação em andamento terminar antes de editar a aplicação.");
        }

        if (hasText(incomingData.getName())) {
            existingApp.setName(incomingData.getName());
        }
        if (incomingData.getDescription() != null) {
            existingApp.setDescription(incomingData.getDescription());
        }
        if (hasText(incomingData.getSshUser())) {
            Hostnames.checkSshUser(incomingData.getSshUser());
            existingApp.setSshUser(incomingData.getSshUser());
        }
        if (hasText(incomingData.getSshPassword())) {
            existingApp.setSshPassword(incomingData.getSshPassword());
        }
        // null = manter; texto vazio = remover todas as chaves
        if (incomingData.getSshPublicKeys() != null) {
            existingApp.setSshPublicKeys(SshPublicKeys.normalize(incomingData.getSshPublicKeys()));
        }
        // null = manter; texto vazio = voltar ao nome da VM. Numa VM já criada vale só quando ela for recriada.
        if (incomingData.getHostname() != null) {
            existingApp.setHostname(Hostnames.normalize(incomingData.getHostname()));
        }
        // Trocar o SO faz o próximo deploy recriar a VM a partir do outro template
        if (incomingData.getOperatingSystem() != null) {
            existingApp.setOperatingSystem(incomingData.getOperatingSystem());
        }
        applySize(existingApp, incomingData);
        // Status e IP não são editáveis: mudam apenas pelo fluxo de deploy/destroy.

        existingApp.setUpdatedAt(LocalDateTime.now());
        return applicationRepository.save(existingApp);
    }

    /**
     * Novo tamanho da VM (campos ausentes = manter). Vale no próximo deploy: CPU e memória são alteradas
     * na VM existente (o Proxmox a reinicia se preciso) e o disco só pode crescer.
     */
    private void applySize(Application app, Application incoming) {
        VmSize current = app.vmSize();
        VmSize requested = VmSize.of(incoming.getCpuCores(), incoming.getMemoryMb(), incoming.getDiskGb(), current);
        if (requested.equals(current)) {
            return;
        }
        requested.validatedForVm();
        if (app.getVmId() != null && requested.diskGb() < current.diskGb()) {
            throw new BusinessException("O disco de uma VM já criada só pode aumentar (atual: " + current.diskGb()
                    + " GB). Para diminuir, remova a infraestrutura e faça o deploy de novo.");
        }
        quotaService.checkAllocation(app.getCreatedById(), app.getId(), requested, current);
        app.setCpuCores(requested.cpuCores());
        app.setMemoryMb(requested.memoryMb());
        app.setDiskGb(requested.diskGb());
    }

    private boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}

package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.UserSettings;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VmSize;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.quota.ResourceQuotaService;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.userSettings.UserSettingsRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Hostnames;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.OperatingSystem;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.SshPublicKeys;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CreateApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepositoryPort;
    private final UserSettingsRepositoryPort userSettingsRepository;
    private final ResourceQuotaService quotaService;

    @Transactional
    public Application execute(Application application, Long userId, String userName, String userEmail) {
        if (isBlank(application.getSshUser()) || isBlank(application.getSshPassword())) {
            throw new BusinessException("Usuário e senha SSH são obrigatórios para criar uma aplicação.");
        }

        // Campo ausente (null) = usa as chaves padrão do usuário (página Minha conta). Texto vazio = sem chaves.
        String keys = application.getSshPublicKeys();
        if (keys == null) {
            keys = userSettingsRepository.findByUserId(userId).map(UserSettings::getDefaultSshPublicKeys).orElse(null);
        }
        application.setSshPublicKeys(SshPublicKeys.normalize(keys));
        application.setOperatingSystem(OperatingSystem.orDefault(application.getOperatingSystem()));
        application.setHostname(Hostnames.normalize(application.getHostname()));
        Hostnames.checkSshUser(application.getSshUser());

        // Recursos ausentes = padrão; a soma com as outras aplicações do usuário precisa caber na cota
        VmSize size = VmSize.of(application.getCpuCores(), application.getMemoryMb(), application.getDiskGb(), VmSize.DEFAULT)
                .validatedForVm();
        quotaService.checkAllocation(userId, null, size, null);
        application.setCpuCores(size.cpuCores());
        application.setMemoryMb(size.memoryMb());
        application.setDiskGb(size.diskGb());

        application.setCreatedById(userId);
        application.setCreatedByName(userName);
        application.setCreatedByEmail(userEmail);

        LocalDateTime now = LocalDateTime.now();
        application.setCreatedAt(now);
        application.setUpdatedAt(now);

        // Status e IP são sempre definidos pelo sistema, nunca pelo cliente
        application.setStatus(ApplicationStatus.DRAFT);
        application.setIpAddress(null);
        application.setLastDeployedAt(null);

        return applicationRepositoryPort.save(application);
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}

import { Banner, ClipboardText } from '@cloudflare/kumo';
import { InfoIcon, WarningCircleIcon } from '@phosphor-icons/react';
import { Card, Details } from '../../components/ui';
import { formatDateTime } from '../../lib/format';
import { countSshKeys, OPERATING_SYSTEMS } from '../../lib/os';
import { formatVmSize } from '../../lib/vmSize';
import type { Application } from '../../types';
import type { TabId } from '../ApplicationDetailPage';
import { LiveOperationPanel } from './LiveOperationPanel';
import { VmCard } from './VmCard';

const inlineLink = 'cursor-pointer font-medium underline underline-offset-2';

export function OverviewTab({ app, onOpenTab }: { app: Application; onOpenTab: (tab: TabId) => void }) {
  const keyCount = countSshKeys(app.sshPublicKeys);
  const sshCommand = app.ipAddress ? `ssh ${app.sshUser}@${app.ipAddress}` : null;

  return (
    <div className="flex flex-col gap-4">
      {app.status === 'DRAFT' && (
        <Banner
          icon={<InfoIcon weight="fill" />}
          title="Próximos passos"
          description={
            <>
              <button type="button" className={inlineLink} onClick={() => onOpenTab('resources')}>Vincule recursos</button> (o que
              será instalado na VM) e clique em <strong>Fazer deploy</strong>.
            </>
          }
        />
      )}
      {app.status === 'DEPLOY_FAILED' && (
        <Banner
          variant="error"
          icon={<WarningCircleIcon weight="fill" />}
          title="O último deploy falhou"
          description={
            <>
              Veja o erro no <button type="button" className={inlineLink} onClick={() => onOpenTab('history')}>histórico</button>. Pode
              ter sobrado uma VM parcial: tente reimplantar ou remova a infraestrutura.
            </>
          }
        />
      )}

      <LiveOperationPanel app={app} onOpenHistory={() => onOpenTab('history')} />

      <VmCard app={app} />

      <Card title="Acesso">
        {sshCommand ? (
          <ClipboardText className="mb-5 max-w-xl" size="base" text={sshCommand} />
        ) : (
          <p className="mb-5 text-kumo-subtle">O comando de acesso aparece aqui depois de um deploy com IP.</p>
        )}
        {keyCount === 0 && (
          <Banner
            className="mb-5"
            size="sm"
            variant="alert"
            icon={<WarningCircleIcon weight="fill" />}
            description={
              <>
                Nenhuma chave SSH cadastrada: os templates não aceitam senha no SSH, então só o console do Proxmox dará acesso. Adicione
                sua chave em{' '}
                <button type="button" className={inlineLink} onClick={() => onOpenTab('settings')}>Configurações</button> antes do deploy.
              </>
            }
          />
        )}
        <Details
          items={[
            { label: 'Hostname', value: app.hostname ?? app.vmName ?? '—', mono: true },
            { label: 'Endereço IP', value: app.ipAddress ?? '—', mono: true },
            { label: 'VM no Proxmox', value: app.vmId ? `VMID ${app.vmId}` : '—', mono: true },
            { label: 'Recursos da VM', value: formatVmSize(app) },
            {
              label: 'Gerenciamento',
              value: app.managementEnabled
                ? 'Ansible (Aplicar configuração)'
                : app.vmId != null
                  ? 'Indisponível: VM criada antes do Ansible'
                  : '—',
            },
            { label: 'Sistema operacional', value: OPERATING_SYSTEMS[app.operatingSystem]?.label ?? app.operatingSystem },
            { label: 'Usuário SSH', value: app.sshUser, mono: true },
            { label: 'Chaves SSH', value: keyCount ? `${keyCount} cadastrada(s)` : 'Nenhuma' },
            { label: 'Último deploy', value: formatDateTime(app.lastDeployedAt) },
            { label: 'Criada em', value: formatDateTime(app.createdAt) },
            { label: 'Atualizada em', value: formatDateTime(app.updatedAt) },
            { label: 'Criada por', value: app.createdBy?.name ?? app.createdBy?.email ?? '—' },
          ]}
        />
      </Card>
    </div>
  );
}

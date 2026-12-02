import type { ApplicationStatus, DeploymentOperation, DeploymentStatus } from '../types';

export type Tone = 'neutral' | 'info' | 'success' | 'warning' | 'danger';

export const APPLICATION_STATUS: Record<ApplicationStatus, { label: string; tone: Tone }> = {
  DRAFT: { label: 'Rascunho', tone: 'neutral' },
  DEPLOYING: { label: 'Implantando', tone: 'info' },
  DEPLOYED: { label: 'Implantada', tone: 'success' },
  DEPLOYED_NO_IP: { label: 'Implantada sem IP', tone: 'warning' },
  DEPLOY_FAILED: { label: 'Falha no deploy', tone: 'danger' },
  DESTROYING: { label: 'Removendo', tone: 'info' },
  DESTROYED: { label: 'Infra removida', tone: 'neutral' },
  DESTROY_FAILED: { label: 'Falha ao remover', tone: 'danger' },
  CONFIGURING: { label: 'Configurando', tone: 'info' },
};

export const DEPLOYMENT_STATUS: Record<DeploymentStatus, { label: string; tone: Tone }> = {
  RUNNING: { label: 'Em andamento', tone: 'info' },
  SUCCEEDED: { label: 'Concluída', tone: 'success' },
  FAILED: { label: 'Falhou', tone: 'danger' },
};

export const OPERATION_LABEL: Record<DeploymentOperation, string> = {
  DEPLOY: 'Deploy',
  DESTROY: 'Remoção',
  CONFIGURE: 'Configuração',
};

/** Há uma operação (Terraform ou Ansible) em andamento. */
export function isBusy(status: ApplicationStatus | undefined): boolean {
  return status === 'DEPLOYING' || status === 'DESTROYING' || status === 'CONFIGURING';
}

/** Pode existir VM no Proxmox (mesmo parcial, após falha). Espelha ApplicationStatus.java. */
export function mayHaveInfrastructure(status: ApplicationStatus | undefined): boolean {
  return status === 'DEPLOYED' || status === 'CONFIGURING' || status === 'DEPLOYED_NO_IP' || status === 'DEPLOY_FAILED' || status === 'DESTROY_FAILED';
}

/** Status de energia da VM no Proxmox. */
export const VM_STATUS: Record<string, { label: string; tone: Tone }> = {
  running: { label: 'Em execução', tone: 'success' },
  stopped: { label: 'Parada', tone: 'neutral' },
  paused: { label: 'Pausada', tone: 'warning' },
  suspended: { label: 'Suspensa', tone: 'warning' },
};

export function vmStatusInfo(status: string): { label: string; tone: Tone } {
  return VM_STATUS[status] ?? { label: status, tone: 'neutral' };
}

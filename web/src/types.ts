// Espelham os DTOs da API (app-service e auth-service).

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export type ApplicationStatus =
  | 'DRAFT'
  | 'DEPLOYING'
  | 'DEPLOYED'
  | 'DEPLOYED_NO_IP'
  | 'DEPLOY_FAILED'
  | 'DESTROYING'
  | 'DESTROYED'
  | 'DESTROY_FAILED'
  | 'CONFIGURING';

export interface UserSummary {
  id: number;
  name: string | null;
  email: string | null;
}

export type OperatingSystem = 'UBUNTU' | 'DEBIAN';

export interface Application {
  id: number;
  name: string;
  description: string | null;
  status: ApplicationStatus;
  sshUser: string;
  sshPublicKeys: string | null;
  operatingSystem: OperatingSystem;
  /** Hostname escolhido; nulo = usa vmName. */
  hostname: string | null;
  /** Nome da VM no Proxmox (app-<id>-<nome>). */
  vmName: string | null;
  ipAddress: string | null;
  /** VMID no Proxmox, gravado após o deploy. */
  vmId: number | null;
  /** A VM tem o usuário de serviço do Ansible: aceita "Aplicar configuração". */
  managementEnabled: boolean;
  /** Recursos da VM (valores efetivos; aplicações antigas: 4 vCPU, 4 GB, 20 GB). */
  cpuCores: number;
  memoryMb: number;
  diskGb: number;
  createdBy: UserSummary | null;
  createdAt: string | null;
  updatedAt: string | null;
  lastDeployedAt: string | null;
}

export interface ApplicationInput {
  name: string;
  description?: string;
  sshUser?: string;
  sshPassword?: string;
  /** Uma chave por linha. Na edição: texto vazio remove todas. */
  sshPublicKeys?: string;
  operatingSystem?: OperatingSystem;
  /** Na edição: texto vazio = voltar ao nome da VM. */
  hostname?: string;
  /** Recursos da VM. Na criação, ausente = padrão; na edição, ausente = manter. */
  cpuCores?: number;
  memoryMb?: number;
  diskGb?: number;
}

export interface VmSize {
  cpuCores: number;
  memoryMb: number;
  diskGb: number;
}

/** Cota do usuário logado (soma de todas as aplicações dele). Admin: unlimited e limit nulo. */
export interface MyQuota {
  unlimited: boolean;
  limit: VmSize | null;
  used: VmSize;
  custom: boolean;
}

export interface UserQuota {
  userId: number;
  ownerName: string | null;
  ownerEmail: string | null;
  limit: VmSize;
  custom: boolean;
  used: VmSize;
  applications: number;
}

export interface QuotaOverview {
  defaults: VmSize;
  users: UserQuota[];
}

/** Usuário cadastrado no auth-service (lista do administrador). */
export interface UserAccount {
  id: number;
  name: string;
  email: string;
  role: 'ADMIN' | 'USER';
}

/** Dados que o administrador edita numa conta */
export interface UserInput {
  name: string;
  email: string;
  role: 'ADMIN' | 'USER';
}

export interface UserUpdateResult {
  /** Só quando o administrador editou a própria conta (o JWT leva e-mail e nome) */
  token: string | null;
  user: UserAccount;
}

export interface ResourceType {
  id: number;
  name: string;
  description: string | null;
}

export interface ResourceTypeInput {
  name: string;
  description?: string;
}

export interface Resource {
  id: number;
  name: string;
  description: string | null;
  version: string | null;
  codeSnippet: string[];
  /** SCRIPT = comandos shell; ANSIBLE = tarefas Ansible (YAML). */
  kind?: ResourceKind;
  ansibleTasks?: string | null;
  active: boolean;
  resourceType: ResourceType | null;
  createdAt: string | null;
  updatedAt: string | null;
}

export type ResourceKind = 'SCRIPT' | 'ANSIBLE';

export interface ResourceInput {
  resourceTypeId: number;
  name: string;
  description?: string;
  version?: string;
  codeSnippet: string[];
  kind?: ResourceKind;
  ansibleTasks?: string;
  active: boolean;
}

/** Vínculo aplicação ↔ recurso. O backend chama o recurso de "resources" (singular de fato). */
export interface ApplicationResourceLink {
  id: number;
  addedAt: string | null;
  /** Quando rodou com sucesso na VM atual; nulo = pendente (ou falhou). */
  appliedAt: string | null;
  /** Final da saída da última tentativa que falhou; o recurso segue pendente e roda de novo na próxima aplicação. */
  lastError?: string | null;
  failedAt?: string | null;
  application: Application;
  resources: Resource;
}

export type DeploymentOperation = 'DEPLOY' | 'DESTROY' | 'CONFIGURE';
export type DeploymentStatus = 'RUNNING' | 'SUCCEEDED' | 'FAILED';

export interface Deployment {
  id: number;
  applicationId: number;
  operation: DeploymentOperation;
  status: DeploymentStatus;
  triggeredById?: number;
  ipAddress?: string;
  errorMessage?: string;
  log?: string;
  startedAt: string;
  finishedAt?: string;
}

export interface AuthUser {
  id: number;
  name: string;
  email: string;
  role?: string;
}

export interface AuthResponse {
  token: string;
  user: AuthUser;
}

/** VM gerida pelo sistema (tag api-created), como o Proxmox a informa. */
export interface VirtualMachine {
  vmid: number;
  name: string | null;
  node: string | null;
  /** running, stopped, paused... */
  status: string;
  cpus: number;
  /** Fração de 0 a 1 do total de vCPUs */
  cpuUsage: number;
  memoryBytes: number;
  maxMemoryBytes: number;
  maxDiskBytes: number;
  uptimeSeconds: number;
  tags: string[];
  /** Aplicação dona; null = VM órfã (só administradores veem) */
  applicationId: number | null;
  applicationName: string | null;
  applicationStatus: ApplicationStatus | null;
  ownerName: string | null;
  ownerEmail: string | null;
}

export interface VirtualMachineList {
  /** OWN: VMs das suas aplicações; ALL: administrador, todas as VMs geridas pelo sistema */
  scope: 'OWN' | 'ALL';
  items: VirtualMachine[];
}

/** Configurações do usuário logado (app-service, /api/me/settings). */
export interface UserSettings {
  /** Chaves SSH públicas padrão, uma por linha; pré-preenchidas em novas aplicações */
  defaultSshPublicKeys: string | null;
  updatedAt: string | null;
}

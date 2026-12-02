import { request } from './client';
import type {
  Application,
  ApplicationInput,
  ApplicationResourceLink,
  AuthResponse,
  Deployment,
  Page,
  Resource,
  ResourceInput,
  ResourceType,
  ResourceTypeInput,
  MyQuota,
  QuotaOverview,
  UserAccount,
  UserInput,
  UserUpdateResult,
  UserSettings,
  VmSize,
  VirtualMachine,
  VirtualMachineList,
} from '../types';

export const authApi = {
  login: (email: string, password: string) =>
    request<AuthResponse>('/api/auth/login', { method: 'POST', body: { email, password } }),
};

export interface ApplicationFilters {
  name?: string;
  status?: string;
  page: number;
  size: number;
}

export const applicationsApi = {
  list: ({ name, status, page, size }: ApplicationFilters) =>
    request<Page<Application>>('/api/applications', {
      query: { name, status, page, size, sort: 'createdAt,desc' },
    }),
  get: (id: number) => request<Application>(`/api/applications/${id}`),
  create: (input: ApplicationInput) =>
    request<Application>('/api/applications', { method: 'POST', body: input }),
  update: (id: number, input: ApplicationInput) =>
    request<Application>(`/api/applications/${id}`, { method: 'PATCH', body: input }),
  remove: (id: number) => request<void>(`/api/applications/${id}`, { method: 'DELETE' }),
  deploy: (id: number) => request<Application>(`/api/applications/${id}/deploy`, { method: 'POST' }),
  destroy: (id: number) => request<Application>(`/api/applications/${id}/destroy`, { method: 'POST' }),
  /** Só Ansible: aplica hostname, usuário, chaves e recursos pendentes na VM existente */
  configure: (id: number) => request<Application>(`/api/applications/${id}/configure`, { method: 'POST' }),
  /** Bilhete de uso único para o WebSocket /terminal/ws */
  terminal: (id: number) =>
    request<{ ticket: string; expiresIn: number; user: string; host: string }>(`/api/applications/${id}/terminal`, { method: 'POST' }),
  deployments: (id: number, page: number, size: number) =>
    request<Page<Deployment>>(`/api/applications/${id}/deployments`, { query: { page, size } }),
  deployment: (id: number, deploymentId: number) =>
    request<Deployment>(`/api/applications/${id}/deployments/${deploymentId}`),
};

export interface ResourceFilters {
  name?: string;
  typeId?: number;
  active?: boolean;
  page: number;
  size: number;
}

export const resourcesApi = {
  list: ({ name, typeId, active, page, size }: ResourceFilters) =>
    request<Page<Resource>>('/api/resources', {
      query: { name, typeId, active, page, size, sort: 'name,asc' },
    }),
  get: (id: number) => request<Resource>(`/api/resources/${id}`),
  create: (input: ResourceInput) => request<Resource>('/api/resources', { method: 'POST', body: input }),
  update: (id: number, input: ResourceInput) =>
    request<Resource>(`/api/resources/${id}`, { method: 'PUT', body: input }),
  toggleActive: (id: number) => request<Resource>(`/api/resources/${id}/active`, { method: 'PATCH' }),
  remove: (id: number) => request<void>(`/api/resources/${id}`, { method: 'DELETE' }),
};

export const resourceTypesApi = {
  list: (page = 0, size = 100, name?: string) =>
    request<Page<ResourceType>>('/api/resource-types', { query: { name, page, size, sort: 'name,asc' } }),
  create: (input: ResourceTypeInput) =>
    request<ResourceType>('/api/resource-types', { method: 'POST', body: input }),
  update: (id: number, input: ResourceTypeInput) =>
    request<ResourceType>(`/api/resource-types/${id}`, { method: 'PUT', body: input }),
  remove: (id: number) => request<void>(`/api/resource-types/${id}`, { method: 'DELETE' }),
};

export const applicationResourcesApi = {
  listByApplication: (applicationId: number) =>
    request<Page<ApplicationResourceLink>>('/api/application-resources', {
      query: { applicationId, page: 0, size: 200 },
    }),
  link: (applicationId: number, resourceId: number) =>
    request<ApplicationResourceLink>('/api/application-resources', {
      method: 'POST',
      body: { applicationId, resourceId },
    }),
  unlink: (linkId: number) => request<void>(`/api/application-resources/${linkId}`, { method: 'DELETE' }),
};

export const virtualMachinesApi = {
  list: () => request<VirtualMachineList>('/api/virtual-machines'),
  get: (vmid: number) => request<VirtualMachine>(`/api/virtual-machines/${vmid}`),
  /** 202: o Proxmox executa em segundo plano */
  start: (vmid: number) => request<void>(`/api/virtual-machines/${vmid}/start`, { method: 'POST' }),
  shutdown: (vmid: number) => request<void>(`/api/virtual-machines/${vmid}/shutdown`, { method: 'POST' }),
};

export const meApi = {
  settings: () => request<UserSettings>('/api/me/settings'),
  /** Texto vazio remove as chaves padrão */
  updateSettings: (defaultSshPublicKeys: string) =>
    request<UserSettings>('/api/me/settings', { method: 'PUT', body: { defaultSshPublicKeys } }),
  quota: () => request<MyQuota>('/api/me/quota'),
  /** auth-service: qualquer usuário troca a própria senha confirmando a atual */
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('/api/users/me/password', { method: 'PUT', body: { currentPassword, newPassword } }),
};

/** Somente administradores. */
export const adminApi = {
  /** Lista do auth-service (sem senha) */
  users: () => request<UserAccount[]>('/api/users'),
  /** Cria a conta com senha inicial (não há cadastro público) */
  createUser: (input: UserInput & { password: string }) =>
    request<UserAccount>('/api/users', { method: 'POST', body: input }),
  /** password ausente mantém a atual; na própria conta volta um token novo */
  updateUser: (id: number, input: UserInput & { password?: string }) =>
    request<UserUpdateResult>(`/api/users/${id}`, { method: 'PUT', body: input }),
  quotas: () => request<QuotaOverview>('/api/admin/quotas'),
  setQuota: (userId: number, limit: VmSize) =>
    request<VmSize>(`/api/admin/quotas/${userId}`, { method: 'PUT', body: limit }),
  /** Volta o usuário para a cota padrão */
  resetQuota: (userId: number) => request<void>(`/api/admin/quotas/${userId}`, { method: 'DELETE' }),
};

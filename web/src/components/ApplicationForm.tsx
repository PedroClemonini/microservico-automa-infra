import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Banner, Button, Input, InputArea, Radio, Select } from '@cloudflare/kumo';
import { WarningIcon } from '@phosphor-icons/react';
import { meApi } from '../api/endpoints';
import { OPERATING_SYSTEMS, validateSshKeys } from '../lib/os';
import { addSize, CPU_OPTIONS, DEFAULT_VM_SIZE, formatMemory, MEMORY_OPTIONS_MB, VM_LIMITS, ZERO_SIZE } from '../lib/vmSize';
import type { Application, ApplicationInput, OperatingSystem, VmSize } from '../types';

// Mesmas regras do ApplicationRequest no backend
const SSH_USER_PATTERN = /^[a-z_][a-z0-9_-]{0,31}$/;
const CONTROL_CHARS = /[\u0000-\u001f\u007f]/;
// Rótulo DNS (mesma regra de Hostnames no backend)
const HOSTNAME_PATTERN = /^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$/;

/** Sugestão de hostname a partir do nome da aplicação. */
function hostnameFrom(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 63)
    .replace(/-+$/, '');
}

interface Props {
  initial?: Application;
  submitLabel: string;
  busy: boolean;
  disabled?: boolean;
  /** Nova aplicação: chaves SSH pré-preenchidas (padrão do usuário em Minha conta). */
  defaultSshPublicKeys?: string | null;
  /** A aplicação pode ter uma VM no Proxmox (trocar o SO recria a VM). */
  hasInfrastructure?: boolean;
  serverErrors: Record<string, string>;
  onSubmit: (input: ApplicationInput) => void;
  onCancel?: () => void;
}

export function ApplicationForm({ initial, submitLabel, busy, disabled, defaultSshPublicKeys, hasInfrastructure, serverErrors, onSubmit, onCancel }: Props) {
  const editing = !!initial;
  const [name, setName] = useState(initial?.name ?? '');
  const [description, setDescription] = useState(initial?.description ?? '');
  const [operatingSystem, setOperatingSystem] = useState<OperatingSystem>(initial?.operatingSystem ?? 'UBUNTU');
  const [hostname, setHostname] = useState(initial?.hostname ?? '');
  // Na criação, acompanha o nome até a pessoa editar o hostname
  const [hostnameTouched, setHostnameTouched] = useState(!!initial);
  const [sshUser, setSshUser] = useState(initial?.sshUser ?? '');
  const [sshPassword, setSshPassword] = useState('');
  const [sshPublicKeys, setSshPublicKeys] = useState(initial ? (initial.sshPublicKeys ?? '') : (defaultSshPublicKeys ?? ''));
  const prefilled = !editing && !!defaultSshPublicKeys;
  const [localErrors, setLocalErrors] = useState<Record<string, string>>({});
  const initialSize: VmSize = initial ?? DEFAULT_VM_SIZE;
  const [cpuCores, setCpuCores] = useState(String(initialSize.cpuCores));
  const [memoryMb, setMemoryMb] = useState(String(initialSize.memoryMb));
  const [diskGb, setDiskGb] = useState(String(initialSize.diskGb));
  // Cota do usuário logado (admin: ilimitada). Sempre atual, porque muda a cada aplicação criada/editada.
  const quota = useQuery({ queryKey: ['me', 'quota'], queryFn: meApi.quota, retry: false, staleTime: 0, refetchOnMount: 'always' });
  // VM já criada: o disco só cresce
  const minDisk = editing && initial.vmId != null ? Math.max(VM_LIMITS.diskGb.min, initial.diskGb) : VM_LIMITS.diskGb.min;
  const size: VmSize = { cpuCores: Number(cpuCores), memoryMb: Number(memoryMb), diskGb: Number(diskGb) };
  const sizeChanged = editing && (size.cpuCores !== initial.cpuCores || size.memoryMb !== initial.memoryMb || size.diskGb !== initial.diskGb);
  // O que sobra da cota para esta aplicação (na edição, o tamanho atual dela já está no "usado")
  const available =
    quota.data && !quota.data.unlimited && quota.data.limit
      ? addSize(addSize(quota.data.limit, quota.data.used, -1), editing ? initialSize : ZERO_SIZE)
      : null;

  const errors = { ...serverErrors, ...localErrors };
  const hostnameValue = hostnameTouched ? hostname : hostnameFrom(name);
  const hostnameChanged = editing && (initial.hostname ?? '') !== hostnameValue.trim();
  const osChanged = editing && initial.operatingSystem !== operatingSystem;

  function submit(e: FormEvent) {
    e.preventDefault();
    const found: Record<string, string> = {};
    if (hostnameValue.trim() && !HOSTNAME_PATTERN.test(hostnameValue.trim())) {
      found.hostname = 'Use letras minúsculas, números e "-" (até 63), sem começar ou terminar com "-".';
    }
    if (!SSH_USER_PATTERN.test(sshUser)) {
      found.sshUser = 'Use letras minúsculas, números, "_" ou "-" (até 32), começando por letra ou "_".';
    }
    if (!editing || sshPassword) {
      if (sshPassword.length < 8 || sshPassword.length > 128) found.sshPassword = 'A senha deve ter entre 8 e 128 caracteres.';
      else if (CONTROL_CHARS.test(sshPassword)) found.sshPassword = 'A senha não pode ter quebras de linha.';
    }
    const keyError = validateSshKeys(sshPublicKeys);
    if (keyError) found.sshPublicKeys = keyError;
    if (!Number.isInteger(size.diskGb) || size.diskGb < minDisk || size.diskGb > VM_LIMITS.diskGb.max) {
      found.diskGb =
        minDisk > VM_LIMITS.diskGb.min
          ? `Use de ${minDisk} a ${VM_LIMITS.diskGb.max} GB: o disco de uma VM já criada só pode aumentar.`
          : `Use de ${VM_LIMITS.diskGb.min} a ${VM_LIMITS.diskGb.max} GB.`;
    }
    // Mesma regra do backend: só barra o que aumenta além do disponível
    if (available) {
      if (size.cpuCores > available.cpuCores && size.cpuCores > (editing ? initialSize.cpuCores : 0)) {
        found.cpuCores = `Sua cota permite até ${Math.max(available.cpuCores, 0)} vCPU para esta aplicação.`;
      }
      if (size.memoryMb > available.memoryMb && size.memoryMb > (editing ? initialSize.memoryMb : 0)) {
        found.memoryMb = `Sua cota permite até ${formatMemory(Math.max(available.memoryMb, 0))} para esta aplicação.`;
      }
      if (!found.diskGb && size.diskGb > available.diskGb && size.diskGb > (editing ? initialSize.diskGb : 0)) {
        found.diskGb = `Sua cota permite até ${Math.max(available.diskGb, 0)} GB para esta aplicação.`;
      }
    }
    setLocalErrors(found);
    if (Object.keys(found).length) return;

    onSubmit({
      name: name.trim(),
      description: description.trim(),
      operatingSystem,
      // Vazio = usa o nome da VM no Proxmox
      hostname: hostnameValue.trim(),
      sshUser,
      // Em edição, senha em branco = manter a atual
      sshPassword: sshPassword || undefined,
      // Texto vazio remove as chaves (o backend normaliza espaços e linhas vazias)
      sshPublicKeys: sshPublicKeys.trim(),
      ...size,
    });
  }

  return (
    <form className="flex flex-col gap-4" onSubmit={submit}>
      <fieldset disabled={disabled} className="m-0 flex min-w-0 flex-col gap-4 border-0 p-0">
        <Input label="Nome" required maxLength={255} value={name} error={errors.name} onChange={(e) => setName(e.target.value)} />
        <InputArea
          label="Descrição"
          rows={3}
          maxLength={1000}
          value={description}
          error={errors.description}
          description="Aparece também na descrição da VM no Proxmox."
          onChange={(e) => setDescription(e.target.value)}
        />

        <Input
          label="Hostname"
          className="font-mono"
          autoComplete="off"
          spellCheck={false}
          passwordManagerIgnore
          maxLength={63}
          value={hostnameValue}
          placeholder={initial?.vmName ?? 'web-01'}
          error={errors.hostname}
          description={
            editing
              ? `Nome da máquina na rede e no terminal. Vazio = ${initial.vmName ?? 'nome da VM no Proxmox'}.`
              : 'Nome da máquina na rede e no terminal. Sugerido a partir do nome; vazio = nome da VM no Proxmox.'
          }
          onChange={(e) => {
            setHostnameTouched(true);
            setHostname(e.target.value.toLowerCase());
          }}
        />
        {hostnameChanged && hasInfrastructure && (
          <Banner
            size="sm"
            variant="alert"
            icon={<WarningIcon weight="fill" />}
            description={
              initial?.managementEnabled ? (
                'Depois de salvar, clique em "Aplicar configuração" para trocar o hostname na VM sem recriá-la.'
              ) : (
                <>
                  Esta VM foi criada antes do gerenciamento por Ansible: ela mantém o hostname atual até ser recriada. Para trocar
                  sem recriar, rode na VM <code className="font-mono">sudo hostnamectl set-hostname {hostnameValue.trim() || initial?.vmName}</code>.
                </>
              )
            }
          />
        )}

        <Radio.Group
          legend="Sistema operacional"
          orientation="horizontal"
          value={operatingSystem}
          onValueChange={(v) => setOperatingSystem(v as OperatingSystem)}
        >
          {(Object.keys(OPERATING_SYSTEMS) as OperatingSystem[]).map((os) => (
            <Radio.Item key={os} value={os} label={`${OPERATING_SYSTEMS[os].label} (${OPERATING_SYSTEMS[os].description})`} />
          ))}
        </Radio.Group>
        {osChanged && hasInfrastructure && (
          <Banner
            size="sm"
            variant="alert"
            icon={<WarningIcon weight="fill" />}
            description="Trocar o sistema operacional faz o próximo deploy apagar a VM atual e criar outra a partir do novo template. Os dados da VM atual serão perdidos."
          />
        )}

        <fieldset className="m-0 flex min-w-0 flex-col gap-3 border-0 p-0">
          <legend className="mb-3 text-base font-semibold">Recursos da VM</legend>
          <div className="grid items-start gap-4 sm:grid-cols-3 [&>*]:min-w-0">
            <Select
              className="w-full"
              label="CPU"
              value={cpuCores}
              items={sizeItems(CPU_OPTIONS, Number(cpuCores), (n) => `${n} vCPU`)}
              error={errors.cpuCores}
              onValueChange={(v) => v && setCpuCores(String(v))}
            />
            <Select
              className="w-full"
              label="Memória"
              value={memoryMb}
              items={sizeItems(MEMORY_OPTIONS_MB, Number(memoryMb), formatMemory)}
              error={errors.memoryMb}
              onValueChange={(v) => v && setMemoryMb(String(v))}
            />
            <Input
              className="w-full min-w-0"
              label="Disco (GB)"
              type="number"
              min={minDisk}
              max={VM_LIMITS.diskGb.max}
              step={1}
              required
              value={diskGb}
              error={errors.diskGb}
              description={minDisk > VM_LIMITS.diskGb.min ? `Só aumenta (atual: ${initial?.diskGb} GB).` : `Mínimo ${VM_LIMITS.diskGb.min} GB.`}
              onChange={(e) => setDiskGb(e.target.value)}
            />
          </div>
          {available && (
            <p className="text-sm text-kumo-subtle">
              Disponível na sua cota para esta aplicação: {Math.max(available.cpuCores, 0)} vCPU ·{' '}
              {formatMemory(Math.max(available.memoryMb, 0))} · {Math.max(available.diskGb, 0)} GB de disco.{' '}
              <Link className="font-medium text-kumo-link hover:underline" to="/account">Ver cota</Link>
            </p>
          )}
          {sizeChanged && hasInfrastructure && (
            <Banner
              size="sm"
              variant="alert"
              icon={<WarningIcon weight="fill" />}
              description="Vale no próximo deploy (Reimplantar): a VM atual é alterada, sem perder dados. Mudar CPU ou memória reinicia a VM."
            />
          )}
        </fieldset>

        <div className="grid gap-4 sm:grid-cols-2">
          <Input
            label="Usuário SSH da VM"
            className="font-mono"
            required
            autoComplete="off"
            spellCheck={false}
            passwordManagerIgnore
            value={sshUser}
            error={errors.sshUser}
            description="Usuário Linux criado na VM, com sudo."
            onChange={(e) => setSshUser(e.target.value.toLowerCase())}
          />
          <Input
            label={editing ? 'Nova senha do usuário' : 'Senha do usuário'}
            type="password"
            autoComplete="new-password"
            required={!editing}
            value={sshPassword}
            error={errors.sshPassword}
            description={
              editing
                ? 'Deixe em branco para manter a atual. Vale para o console do Proxmox; o SSH é por chave.'
                : 'Para o console do Proxmox (o template não aceita senha no SSH). Entre 8 e 128 caracteres.'
            }
            onChange={(e) => setSshPassword(e.target.value)}
          />
        </div>

        <InputArea
          label="Chaves SSH públicas"
          className="font-mono text-xs"
          rows={3}
          spellCheck={false}
          placeholder="ssh-ed25519 AAAAC3Nza... voce@seu-computador"
          value={sshPublicKeys}
          error={errors.sshPublicKeys}
          description={
            <>
              Uma por linha, até 10. É o conteúdo do arquivo <code className="font-mono">~/.ssh/id_ed25519.pub</code> (nunca a chave
              privada). Sem chave você não consegue entrar por SSH, porque o login por senha é desativado nos templates. As chaves são
              aplicadas no deploy.
              {prefilled && (
                <>
                  {' '}Preenchido com as suas chaves padrão de{' '}
                  <Link className="font-medium text-kumo-link hover:underline" to="/account">Minha conta</Link>.
                </>
              )}
              {!editing && !defaultSshPublicKeys && (
                <>
                  {' '}Dica: cadastre uma chave padrão em{' '}
                  <Link className="font-medium text-kumo-link hover:underline" to="/account">Minha conta</Link> para não colar toda vez.
                </>
              )}
            </>
          }
          onChange={(e) => setSshPublicKeys(e.target.value)}
        />
      </fieldset>
      <div className="flex justify-end gap-2">
        {onCancel && <Button onClick={onCancel}>Cancelar</Button>}
        <Button type="submit" variant="primary" loading={busy} disabled={disabled}>
          {submitLabel}
        </Button>
      </div>
    </form>
  );
}

/** Opções do Select; inclui o valor atual se ele não estiver na lista (ex.: definido pela API). */
function sizeItems(options: number[], current: number, label: (n: number) => string): Record<string, string> {
  const values = options.includes(current) || !Number.isFinite(current) ? options : [...options, current].sort((a, b) => a - b);
  return Object.fromEntries(values.map((n) => [String(n), label(n)]));
}

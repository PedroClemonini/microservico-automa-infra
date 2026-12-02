import { useEffect, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Banner, Button, Checkbox, Field, Input, InputArea, LinkButton, Select } from '@cloudflare/kumo';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, errorMessage } from '../api/client';
import { resourcesApi, resourceTypesApi } from '../api/endpoints';
import { InfoIcon } from '@phosphor-icons/react';
import { CommandListEditor } from '../components/CommandListEditor';
import { useToast } from '../components/Toast';
import { BackLink, Card, ErrorState, PageHeader, Spinner } from '../components/ui';
import type { Resource, ResourceInput, ResourceKind } from '../types';

interface FormState {
  resourceTypeId: string;
  name: string;
  version: string;
  description: string;
  active: boolean;
  codeSnippet: string[];
  kind: ResourceKind;
  ansibleTasks: string;
}

const EMPTY: FormState = {
  resourceTypeId: '', name: '', version: '', description: '', active: true, codeSnippet: [''], kind: 'SCRIPT', ansibleTasks: '',
};

const KIND_ITEMS: Record<ResourceKind, string> = {
  ANSIBLE: 'Tarefas Ansible (recomendado)',
  SCRIPT: 'Script (comandos shell)',
};

const ANSIBLE_EXAMPLE = `- name: Instalar nginx
  ansible.builtin.apt:
    name: nginx
    state: present
    update_cache: true

- name: Ligar o nginx
  ansible.builtin.service:
    name: nginx
    state: started
    enabled: true`;

const ALLOWED_MODULES =
  'apt, apt_repository, package, service, systemd_service, file, copy (content), lineinfile, blockinfile, replace, user, group, command, shell, get_url, unarchive (remote_src), git, pip, cron, wait_for, hostname';

/** Erro de validação do backend: "Tarefas Ansible inválidas: a | b" */
function ansibleErrors(err: unknown): string[] | null {
  const message = errorMessage(err);
  const prefix = 'Tarefas Ansible inválidas: ';
  if (message.startsWith(prefix)) return message.slice(prefix.length).split(' | ');
  if (message.startsWith('Escreva as tarefas Ansible')) return [message];
  return null;
}

function fromResource(r: Resource): FormState {
  return {
    resourceTypeId: r.resourceType ? String(r.resourceType.id) : '',
    name: r.name,
    version: r.version ?? '',
    description: r.description ?? '',
    active: r.active,
    codeSnippet: r.codeSnippet?.length ? r.codeSnippet : [''],
    kind: r.kind === 'ANSIBLE' ? 'ANSIBLE' : 'SCRIPT',
    ansibleTasks: r.ansibleTasks ?? '',
  };
}

export function ResourceFormPage() {
  const { id } = useParams();
  const resourceId = id ? Number(id) : null;
  const navigate = useNavigate();
  const toast = useToast();
  const queryClient = useQueryClient();

  const types = useQuery({ queryKey: ['resource-types'], queryFn: () => resourceTypesApi.list() });
  const existing = useQuery({
    queryKey: ['resource', resourceId],
    queryFn: () => resourcesApi.get(resourceId!),
    enabled: resourceId !== null,
  });

  const [form, setForm] = useState<FormState>(EMPTY);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [taskErrors, setTaskErrors] = useState<string[] | null>(null);

  useEffect(() => {
    if (existing.data) setForm(fromResource(existing.data));
  }, [existing.data]);

  const save = useMutation({
    mutationFn: (input: ResourceInput) => (resourceId ? resourcesApi.update(resourceId, input) : resourcesApi.create(input)),
    onSuccess: () => {
      toast.success(resourceId ? 'Recurso atualizado.' : 'Recurso criado.');
      void queryClient.invalidateQueries({ queryKey: ['resources'] });
      void queryClient.invalidateQueries({ queryKey: ['resource', resourceId] });
      navigate('/resources');
    },
    onError: (err) => {
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors);
      const tasks = ansibleErrors(err);
      setTaskErrors(tasks);
      toast.error(tasks ? 'Corrija as tarefas Ansible.' : errorMessage(err));
    },
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    const commands = form.codeSnippet.map((c) => c.trim()).filter(Boolean);
    if (!form.resourceTypeId) {
      setFieldErrors({ resourceTypeId: 'Escolha um tipo.' });
      return;
    }
    save.mutate({
      resourceTypeId: Number(form.resourceTypeId),
      name: form.name.trim(),
      version: form.version.trim() || undefined,
      description: form.description.trim() || undefined,
      active: form.active,
      kind: form.kind,
      codeSnippet: form.kind === 'SCRIPT' ? commands : [],
      ansibleTasks: form.kind === 'ANSIBLE' ? form.ansibleTasks : undefined,
    });
  }

  if (resourceId !== null && existing.isPending) return <Spinner />;
  if (resourceId !== null && existing.isError) return <ErrorState message={errorMessage(existing.error)} />;

  const noTypes = types.isSuccess && types.data.content.length === 0;
  const typeItems = Object.fromEntries((types.data?.content ?? []).map((t) => [String(t.id), t.name]));

  return (
    <>
      <PageHeader
        back={<BackLink to="/resources">Recursos</BackLink>}
        title={resourceId ? 'Editar recurso' : 'Novo recurso'}
        subtitle="O que instalar ou configurar na VM. Roda como root, pelo ansible-service, no deploy e em Aplicar configuração. Alterar o conteúdo deixa o recurso pendente nas aplicações onde já foi aplicado."
      />
      {noTypes && (
        <Banner
          className="mb-4 max-w-4xl"
          icon={<InfoIcon weight="fill" />}
          title="Nenhum tipo de recurso cadastrado"
          description={
            <>
              Todo recurso precisa de um tipo.{' '}
              <Link className="font-medium underline underline-offset-2" to="/resource-types">Crie um tipo de recurso</Link> antes de continuar.
            </>
          }
        />
      )}
      <Card className="max-w-4xl">
        <form className="flex flex-col gap-4" onSubmit={onSubmit}>
          <div className="grid gap-4 sm:grid-cols-2">
            <Select
              label="Tipo"
              required
              placeholder="Selecione..."
              loading={types.isPending}
              value={form.resourceTypeId || null}
              items={typeItems}
              error={fieldErrors.resourceTypeId}
              onValueChange={(v) => setForm({ ...form, resourceTypeId: v ? String(v) : '' })}
            />
            <Input label="Nome" required maxLength={255} value={form.name} error={fieldErrors.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            <Input
              label="Versão"
              maxLength={50}
              value={form.version}
              error={fieldErrors.version}
              description="Opcional, ex.: 1.24"
              onChange={(e) => setForm({ ...form, version: e.target.value })}
            />
            <div className="flex items-end pb-2">
              <Checkbox
                label="Ativo (pode ser vinculado a aplicações)"
                checked={form.active}
                onCheckedChange={(active) => setForm({ ...form, active })}
              />
            </div>
          </div>
          <InputArea
            label="Descrição"
            rows={2}
            value={form.description}
            error={fieldErrors.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
          />
          <Select
            className="w-full max-w-sm"
            label="Formato"
            value={form.kind}
            items={KIND_ITEMS}
            onValueChange={(v) => {
              setTaskErrors(null);
              setForm({ ...form, kind: v === 'ANSIBLE' ? 'ANSIBLE' : 'SCRIPT' });
            }}
          />
          {form.kind === 'ANSIBLE' ? (
            <div className="flex flex-col gap-2">
              <InputArea
                label="Tarefas Ansible (YAML)"
                className="font-mono text-xs"
                rows={14}
                spellCheck={false}
                placeholder={ANSIBLE_EXAMPLE}
                value={form.ansibleTasks}
                error={fieldErrors.ansibleTasks}
                onChange={(e) => {
                  setForm({ ...form, ansibleTasks: e.target.value });
                  if (taskErrors) setTaskErrors(null);
                }}
                description={
                  <>
                    Uma lista de tarefas, como dentro de <code className="font-mono">tasks:</code> de um playbook. Por segurança só são
                    aceitos os módulos {ALLOWED_MODULES}; e só as palavras-chave <code className="font-mono">name</code> e{' '}
                    <code className="font-mono">become</code>. Não são aceitos <code className="font-mono">when</code>,{' '}
                    <code className="font-mono">loop</code>, <code className="font-mono">vars</code>,{' '}
                    <code className="font-mono">delegate_to</code>, <code className="font-mono">include</code> nem expressões{' '}
                    <code className="font-mono">{'{{ }}'}</code> (ficam como texto literal). Tudo roda na VM, nunca no servidor.
                  </>
                }
              />
              {!form.ansibleTasks && (
                <div>
                  <Button type="button" size="sm" variant="ghost" onClick={() => setForm({ ...form, ansibleTasks: ANSIBLE_EXAMPLE })}>
                    Usar exemplo (nginx)
                  </Button>
                </div>
              )}
              {taskErrors && (
                <Banner
                  variant="error"
                  title="As tarefas não passaram na validação"
                  description={
                    <ul className="list-disc pl-5">
                      {taskErrors.map((e) => (
                        <li key={e}>{e}</li>
                      ))}
                    </ul>
                  }
                />
              )}
            </div>
          ) : (
            <Field
              label="Comandos"
              error={fieldErrors.codeSnippet ? { message: fieldErrors.codeSnippet, match: true } : undefined}
              description="Um comando por linha; rodam num script bash que para no primeiro erro. Colar um bloco com várias linhas cria um comando para cada linha."
            >
              <CommandListEditor id="commands" value={form.codeSnippet} onChange={(codeSnippet) => setForm({ ...form, codeSnippet })} />
            </Field>
          )}
          <div className="flex justify-end gap-2">
            <LinkButton href="/resources">Cancelar</LinkButton>
            <Button type="submit" variant="primary" loading={save.isPending} disabled={noTypes}>
              Salvar recurso
            </Button>
          </div>
        </form>
      </Card>
    </>
  );
}

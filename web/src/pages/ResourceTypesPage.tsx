import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Button, Input, InputArea, Table } from '@cloudflare/kumo';
import { PlusIcon } from '@phosphor-icons/react';
import { ApiError, errorMessage } from '../api/client';
import { resourceTypesApi } from '../api/endpoints';
import { ConfirmDialog, Modal } from '../components/Modal';
import { useToast } from '../components/Toast';
import { EmptyState, ErrorState, PageHeader, Spinner, TableCard } from '../components/ui';
import type { ResourceType } from '../types';

type Editing = { mode: 'create' } | { mode: 'edit'; type: ResourceType } | null;

export function ResourceTypesPage() {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState<Editing>(null);
  const [deleting, setDeleting] = useState<ResourceType | null>(null);

  const query = useQuery({ queryKey: ['resource-types'], queryFn: () => resourceTypesApi.list() });

  const remove = useMutation({
    mutationFn: (id: number) => resourceTypesApi.remove(id),
    onSuccess: () => {
      toast.success('Tipo excluído.');
      setDeleting(null);
      void queryClient.invalidateQueries({ queryKey: ['resource-types'] });
    },
    onError: (err) => {
      toast.error(errorMessage(err));
      setDeleting(null);
    },
  });

  const types = query.data?.content ?? [];

  return (
    <>
      <PageHeader
        title="Tipos de recurso"
        subtitle="Categorias para organizar seus recursos (ex.: banco de dados, servidor web, linguagem)."
        actions={
          <Button variant="primary" icon={<PlusIcon />} onClick={() => setEditing({ mode: 'create' })}>
            Novo tipo
          </Button>
        }
      />

      <TableCard>
        {query.isPending ? (
          <Spinner />
        ) : query.isError ? (
          <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />
        ) : types.length === 0 ? (
          <EmptyState
            title="Nenhum tipo cadastrado"
            description="Crie um tipo antes de cadastrar recursos."
            action={<Button variant="primary" onClick={() => setEditing({ mode: 'create' })}>Criar primeiro tipo</Button>}
          />
        ) : (
          <Table>
            <Table.Header>
              <Table.Row>
                <Table.Head>Nome</Table.Head>
                <Table.Head>Descrição</Table.Head>
                <Table.Head aria-label="Ações" />
              </Table.Row>
            </Table.Header>
            <Table.Body>
              {types.map((t) => (
                <Table.Row key={t.id}>
                  <Table.Cell className="font-semibold">{t.name}</Table.Cell>
                  <Table.Cell className="text-kumo-subtle">{t.description || '—'}</Table.Cell>
                  <Table.Cell className="text-right whitespace-nowrap">
                    <Button variant="ghost" size="sm" onClick={() => setEditing({ mode: 'edit', type: t })}>
                      Editar
                    </Button>
                    <Button variant="secondary-destructive" size="sm" className="ml-1" onClick={() => setDeleting(t)}>
                      Excluir
                    </Button>
                  </Table.Cell>
                </Table.Row>
              ))}
            </Table.Body>
          </Table>
        )}
      </TableCard>

      {editing && <ResourceTypeModal editing={editing} onClose={() => setEditing(null)} />}

      <ConfirmDialog
        open={!!deleting}
        title="Excluir tipo de recurso"
        message={<p>Excluir o tipo <strong>{deleting?.name}</strong>? Só é possível excluir tipos sem recursos associados.</p>}
        confirmLabel="Excluir"
        danger
        busy={remove.isPending}
        onConfirm={() => deleting && remove.mutate(deleting.id)}
        onCancel={() => setDeleting(null)}
      />
    </>
  );
}

function ResourceTypeModal({ editing, onClose }: { editing: Exclude<Editing, null>; onClose: () => void }) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const initial = editing.mode === 'edit' ? editing.type : null;
  const [name, setName] = useState(initial?.name ?? '');
  const [description, setDescription] = useState(initial?.description ?? '');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const save = useMutation({
    mutationFn: () => {
      const input = { name: name.trim(), description: description.trim() || undefined };
      return initial ? resourceTypesApi.update(initial.id, input) : resourceTypesApi.create(input);
    },
    onSuccess: () => {
      toast.success(initial ? 'Tipo atualizado.' : 'Tipo criado.');
      void queryClient.invalidateQueries({ queryKey: ['resource-types'] });
      onClose();
    },
    onError: (err) => {
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors);
      toast.error(errorMessage(err));
    },
  });

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    save.mutate();
  }

  return (
    <Modal
      open
      size="lg"
      title={initial ? 'Editar tipo de recurso' : 'Novo tipo de recurso'}
      onClose={onClose}
      footer={
        <>
          <Button onClick={onClose}>Cancelar</Button>
          <Button type="submit" form="resource-type-form" variant="primary" loading={save.isPending}>
            Salvar
          </Button>
        </>
      }
    >
      <form id="resource-type-form" className="flex flex-col gap-4" onSubmit={onSubmit}>
        <Input label="Nome" required maxLength={50} autoFocus value={name} error={fieldErrors.name} onChange={(e) => setName(e.target.value)} />
        <InputArea label="Descrição" rows={3} value={description} error={fieldErrors.description} onChange={(e) => setDescription(e.target.value)} />
      </form>
    </Modal>
  );
}

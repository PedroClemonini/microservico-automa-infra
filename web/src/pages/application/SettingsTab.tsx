import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Banner, Button } from '@cloudflare/kumo';
import { InfoIcon, TrashIcon } from '@phosphor-icons/react';
import { ApiError, errorMessage } from '../../api/client';
import { applicationsApi } from '../../api/endpoints';
import { ApplicationForm } from '../../components/ApplicationForm';
import { ConfirmDialog } from '../../components/Modal';
import { useToast } from '../../components/Toast';
import { Card } from '../../components/ui';
import { isBusy, mayHaveInfrastructure } from '../../lib/status';
import type { Application, ApplicationInput } from '../../types';

export function SettingsTab({ app }: { app: Application }) {
  const toast = useToast();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({});
  const [confirmDelete, setConfirmDelete] = useState(false);
  const busy = isBusy(app.status);
  const hasInfra = mayHaveInfrastructure(app.status);

  const update = useMutation({
    mutationFn: (input: ApplicationInput) => applicationsApi.update(app.id, input),
    onSuccess: (updated) => {
      queryClient.setQueryData(['application', app.id], updated);
      void queryClient.invalidateQueries({ queryKey: ['applications'] });
      setServerErrors({});
      toast.success(
        !hasInfra
          ? 'Alterações salvas.'
          : updated.managementEnabled
            ? 'Alterações salvas. Use "Aplicar configuração" (ou Reimplantar, se mudou CPU, memória ou disco).'
            : 'Alterações salvas. Reimplante para aplicá-las na VM.',
      );
    },
    onError: (err) => {
      if (err instanceof ApiError) setServerErrors(err.fieldErrors);
      toast.error(errorMessage(err));
    },
  });

  const remove = useMutation({
    mutationFn: () => applicationsApi.remove(app.id),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ['application', app.id] });
      void queryClient.invalidateQueries({ queryKey: ['applications'] });
      toast.success('Aplicação excluída.');
      navigate('/applications', { replace: true });
    },
    onError: (err) => {
      setConfirmDelete(false);
      toast.error(errorMessage(err));
    },
  });

  const deleteBlocked = busy
    ? 'Aguarde a operação em andamento terminar.'
    : hasInfra
      ? 'Esta aplicação pode ter uma VM no Proxmox. Use "Remover infraestrutura" antes de excluir.'
      : null;

  return (
    <div className="flex max-w-3xl flex-col gap-4">
      <Card title="Dados da aplicação">
        {busy && (
          <Banner
            className="mb-4"
            size="sm"
            icon={<InfoIcon weight="fill" />}
            description="A edição fica bloqueada enquanto uma operação está em andamento."
          />
        )}
        <ApplicationForm
          key={app.updatedAt ?? app.id}
          initial={app}
          submitLabel="Salvar alterações"
          busy={update.isPending}
          disabled={busy}
          hasInfrastructure={hasInfra}
          serverErrors={serverErrors}
          onSubmit={(input) => update.mutate(input)}
        />
      </Card>

      <Card title="Excluir aplicação" className="ring-kumo-danger/40">
        <p className="text-kumo-subtle">Remove a aplicação, seus vínculos com recursos e o histórico de execuções. Não pode ser desfeito.</p>
        {deleteBlocked && <p className="mt-2 text-sm text-kumo-subtle">{deleteBlocked}</p>}
        <Button className="mt-4" variant="destructive" icon={<TrashIcon />} disabled={!!deleteBlocked} onClick={() => setConfirmDelete(true)}>
          Excluir aplicação
        </Button>
      </Card>

      <ConfirmDialog
        open={confirmDelete}
        title="Excluir aplicação"
        message={<p>Excluir <strong>{app.name}</strong> definitivamente? O histórico de deploys também será apagado.</p>}
        confirmLabel="Excluir"
        danger
        busy={remove.isPending}
        onConfirm={() => remove.mutate()}
        onCancel={() => setConfirmDelete(false)}
      />
    </div>
  );
}

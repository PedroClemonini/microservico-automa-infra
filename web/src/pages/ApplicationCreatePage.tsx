import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, errorMessage } from '../api/client';
import { applicationsApi, meApi } from '../api/endpoints';
import { ApplicationForm } from '../components/ApplicationForm';
import { useToast } from '../components/Toast';
import { BackLink, Card, PageHeader, Spinner } from '../components/ui';

export function ApplicationCreatePage() {
  const navigate = useNavigate();
  const toast = useToast();
  const queryClient = useQueryClient();
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({});
  // Chaves padrão do usuário; se falhar, o formulário abre vazio mesmo assim
  const settings = useQuery({ queryKey: ['me', 'settings'], queryFn: meApi.settings, retry: false });

  const create = useMutation({
    mutationFn: applicationsApi.create,
    onSuccess: (app) => {
      void queryClient.invalidateQueries({ queryKey: ['applications'] });
      toast.success('Aplicação criada. Agora vincule recursos e faça o deploy.');
      navigate(`/applications/${app.id}?tab=resources`);
    },
    onError: (err) => {
      if (err instanceof ApiError) setServerErrors(err.fieldErrors);
      toast.error(errorMessage(err));
    },
  });

  return (
    <>
      <PageHeader
        back={<BackLink to="/applications">Aplicações</BackLink>}
        title="Nova aplicação"
        subtitle="Cada aplicação vira uma VM (Ubuntu ou Debian) no Proxmox, configurada com os recursos que você vincular."
      />
      <Card className="max-w-3xl">
        {settings.isPending ? (
          <Spinner />
        ) : (
        <ApplicationForm
          submitLabel="Criar aplicação"
          defaultSshPublicKeys={settings.data?.defaultSshPublicKeys}
          busy={create.isPending}
          serverErrors={serverErrors}
          onSubmit={(input) => create.mutate(input)}
          onCancel={() => navigate('/applications')}
        />
        )}
      </Card>
    </>
  );
}

import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, Button, InputArea } from '@cloudflare/kumo';
import { FloppyDiskIcon } from '@phosphor-icons/react';
import { ApiError, errorMessage } from '../api/client';
import { meApi } from '../api/endpoints';
import { useSession } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import { Card, Details, ErrorState, PageHeader, Spinner } from '../components/ui';
import { formatDateTime } from '../lib/format';
import { exceeds, formatVmSize } from '../lib/vmSize';
import { QuotaMeters } from '../components/QuotaMeters';
import { countSshKeys, validateSshKeys } from '../lib/os';

export function AccountPage() {
  const session = useSession();
  const toast = useToast();
  const queryClient = useQueryClient();
  const settings = useQuery({ queryKey: ['me', 'settings'], queryFn: meApi.settings });
  const quota = useQuery({ queryKey: ['me', 'quota'], queryFn: meApi.quota, staleTime: 0, refetchOnMount: 'always' });

  const [keys, setKeys] = useState('');
  const [error, setError] = useState<string | null>(null);
  const saved = settings.data?.defaultSshPublicKeys ?? '';

  // Carrega o valor salvo no campo quando chega do servidor
  useEffect(() => {
    if (settings.isSuccess) setKeys(settings.data.defaultSshPublicKeys ?? '');
  }, [settings.isSuccess, settings.data]);

  const save = useMutation({
    mutationFn: (text: string) => meApi.updateSettings(text),
    onSuccess: (data) => {
      queryClient.setQueryData(['me', 'settings'], data);
      setKeys(data.defaultSshPublicKeys ?? '');
      toast.success(data.defaultSshPublicKeys ? 'Chaves SSH padrão salvas.' : 'Chaves SSH padrão removidas.');
    },
    onError: (err) => {
      setError(err instanceof ApiError && err.fieldErrors.defaultSshPublicKeys ? err.fieldErrors.defaultSshPublicKeys : errorMessage(err));
    },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    const found = validateSshKeys(keys);
    setError(found);
    if (!found) save.mutate(keys.trim());
  }

  const dirty = keys.trim() !== saved.trim();
  const count = countSshKeys(saved);

  return (
    <>
      <PageHeader title="Minha conta" subtitle="Seus dados de acesso e preferências usadas ao criar aplicações." />

      <div className="flex max-w-3xl flex-col gap-4">
        <Card title="Perfil">
          <Details
            items={[
              { label: 'Nome', value: session.user.name },
              { label: 'E-mail', value: session.user.email },
              {
                label: 'Perfil de acesso',
                value: session.isAdmin ? <Badge variant="info">Administrador</Badge> : <Badge variant="neutral">Usuário</Badge>,
              },
            ]}
          />
        </Card>

        <Card title="Cota de recursos">
          {quota.isPending ? (
            <Spinner />
          ) : quota.isError ? (
            <ErrorState message={errorMessage(quota.error)} onRetry={() => quota.refetch()} />
          ) : quota.data.unlimited || !quota.data.limit ? (
            <p className="text-kumo-subtle">
              Administradores não têm cota. Suas aplicações reservam hoje {formatVmSize(quota.data.used)}.
            </p>
          ) : (
            <div className="flex flex-col gap-4">
              <p className="text-kumo-subtle">
                Soma dos recursos das VMs de todas as suas aplicações, com ou sem deploy. Para liberar cota, reduza ou exclua
                aplicações. {quota.data.custom ? 'Cota definida por um administrador.' : 'Cota padrão.'}
              </p>
              <QuotaMeters used={quota.data.used} limit={quota.data.limit} />
              {exceeds(quota.data.used, quota.data.limit) && (
                <p className="text-sm text-kumo-danger">
                  Suas aplicações passam da cota: novos deploys ficam bloqueados até você reduzir recursos ou um administrador
                  aumentar a cota.
                </p>
              )}
            </div>
          )}
        </Card>

        <Card title="Chaves SSH padrão">
          {settings.isPending ? (
            <Spinner />
          ) : settings.isError ? (
            <ErrorState message={errorMessage(settings.error)} onRetry={() => settings.refetch()} />
          ) : (
            <form className="flex flex-col gap-4" onSubmit={submit}>
              <p className="text-kumo-subtle">
                Já vêm preenchidas ao criar uma aplicação, e você pode ajustar em cada uma. Alterar aqui não muda aplicações que já
                existem nem VMs já criadas.
              </p>
              <InputArea
                label="Chaves SSH públicas"
                className="font-mono text-xs"
                rows={4}
                spellCheck={false}
                placeholder="ssh-ed25519 AAAAC3Nza... voce@seu-computador"
                value={keys}
                error={error ?? undefined}
                description={
                  <>
                    Uma por linha, até 10. É o conteúdo do arquivo <code className="font-mono">~/.ssh/id_ed25519.pub</code> (nunca a
                    chave privada). Deixe vazio e salve para remover.
                  </>
                }
                onChange={(e) => {
                  setKeys(e.target.value);
                  if (error) setError(null);
                }}
              />
              <div className="flex flex-wrap items-center justify-between gap-3">
                <span className="text-sm text-kumo-subtle">
                  {count ? `${count} chave(s) salva(s)` : 'Nenhuma chave salva'}
                  {settings.data.updatedAt && ` · atualizado em ${formatDateTime(settings.data.updatedAt)}`}
                </span>
                <Button type="submit" variant="primary" icon={<FloppyDiskIcon />} loading={save.isPending} disabled={!dirty}>
                  Salvar
                </Button>
              </div>
            </form>
          )}
        </Card>
      </div>
    </>
  );
}

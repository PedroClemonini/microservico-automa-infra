import { Button, LayerCard, Meter, cn } from '@cloudflare/kumo';
import { ClockCounterClockwiseIcon } from '@phosphor-icons/react';
import { LogViewer } from '../../components/LogViewer';
import { useRealtime, useLiveOperation } from '../../realtime/RealtimeContext';
import { isBusy, OPERATION_LABEL } from '../../lib/status';
import type { Application } from '../../types';

/** Progresso e log ao vivo da operação atual (ou da última vista nesta sessão do navegador). */
export function LiveOperationPanel({ app, onOpenHistory }: { app: Application; onOpenHistory: () => void }) {
  const live = useLiveOperation(app.id);
  const { connected } = useRealtime();
  const busy = isBusy(app.status);

  if (!live && !busy) return null;

  const failed = live ? live.progress < 0 : false;
  const progress = live ? (failed ? 100 : Math.max(live.progress, 3)) : 3;
  const title = live ? OPERATION_LABEL[live.operation] : app.status === 'DESTROYING' ? 'Remoção' : app.status === 'CONFIGURING' ? 'Configuração' : 'Deploy';

  return (
    <LayerCard className="flex flex-col gap-3 p-5">
      <div className="flex items-start justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold">{busy ? `${title} em andamento` : `Última operação: ${title}`}</h2>
          <p className="text-kumo-subtle">{live?.message ?? 'Aguardando eventos do servidor...'}</p>
        </div>
        {!busy && (
          <Button variant="ghost" size="sm" icon={<ClockCounterClockwiseIcon />} onClick={onOpenHistory}>
            Ver no histórico
          </Button>
        )}
      </div>
      <Meter
        label={failed ? 'Falhou' : busy ? 'Progresso' : 'Concluído'}
        showValue={!failed}
        value={progress}
        indicatorClassName={cn('transition-[width] duration-500', failed && 'bg-kumo-danger', busy && 'animate-pulse')}
      />
      {!connected && busy && (
        <p className="text-sm text-kumo-subtle">Sem conexão em tempo real no momento; o status é atualizado a cada 5 s.</p>
      )}
      <LogViewer
        lines={live?.lines ?? []}
        emptyText={busy ? 'A saída do Terraform aparece aqui conforme chega. Se você recarregou a página, o log completo fica no histórico ao final.' : 'Sem saída.'}
      />
    </LayerCard>
  );
}

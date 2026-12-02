import { useEffect, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Button } from '@cloudflare/kumo';
import { PlayIcon, PowerIcon } from '@phosphor-icons/react';
import { errorMessage } from '../api/client';
import { virtualMachinesApi } from '../api/endpoints';
import type { VirtualMachine } from '../types';
import { ConfirmDialog } from './Modal';
import { useToast } from './Toast';

type Action = 'start' | 'shutdown';

/** Tempo máximo esperando o Proxmox refletir a mudança (o desligamento é forçado após 120 s). */
const PENDING_TIMEOUT_MS = 150_000;

/**
 * Botão Ligar/Desligar de uma VM gerida pelo sistema.
 * O backend autoriza: dono da aplicação ou administrador. Desligar pede confirmação.
 */
export function VmPowerControl({ vm, disabled, size = 'sm' }: { vm: VirtualMachine; disabled?: boolean; size?: 'sm' | 'base' }) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [confirm, setConfirm] = useState(false);
  const [pending, setPending] = useState<Action | null>(null);
  const running = vm.status === 'running';

  // A ação terminou quando o status muda (ou desiste depois do tempo limite)
  useEffect(() => {
    if (!pending) return;
    if ((pending === 'start' && running) || (pending === 'shutdown' && vm.status === 'stopped')) {
      setPending(null);
      return;
    }
    const timer = window.setTimeout(() => setPending(null), PENDING_TIMEOUT_MS);
    return () => window.clearTimeout(timer);
  }, [pending, running, vm.status]);

  // Enquanto espera, atualiza o status com mais frequência
  useEffect(() => {
    if (!pending) return;
    const refresh = () => {
      void queryClient.invalidateQueries({ queryKey: ['virtual-machines'] });
      void queryClient.invalidateQueries({ queryKey: ['virtual-machine', vm.vmid] });
    };
    const timer = window.setInterval(refresh, 4000);
    return () => window.clearInterval(timer);
  }, [pending, queryClient, vm.vmid]);

  const power = useMutation({
    mutationFn: (action: Action) => (action === 'start' ? virtualMachinesApi.start(vm.vmid) : virtualMachinesApi.shutdown(vm.vmid)),
    onSuccess: (_, action) => {
      setConfirm(false);
      setPending(action);
      toast.info(action === 'start' ? `Ligando a VM ${vm.name ?? vm.vmid}...` : `Desligando a VM ${vm.name ?? vm.vmid}...`);
    },
    onError: (err) => {
      setConfirm(false);
      toast.error(errorMessage(err));
    },
  });

  if (pending) {
    return (
      <Button size={size} variant="secondary" loading disabled>
        {pending === 'start' ? 'Ligando...' : 'Desligando...'}
      </Button>
    );
  }

  return (
    <>
      {running ? (
        <Button size={size} variant="secondary" icon={<PowerIcon />} disabled={disabled} onClick={() => setConfirm(true)}>
          Desligar
        </Button>
      ) : (
        <Button
          size={size}
          variant="secondary"
          icon={<PlayIcon />}
          disabled={disabled || vm.status !== 'stopped'}
          loading={power.isPending}
          onClick={() => power.mutate('start')}
        >
          Ligar
        </Button>
      )}
      <ConfirmDialog
        open={confirm}
        title="Desligar VM"
        message={
          <>
            <p>
              Desligar <strong>{vm.name ?? `VM ${vm.vmid}`}</strong> (VMID {vm.vmid})? O sistema operacional recebe o pedido de
              desligamento; se não desligar em 2 minutos, o Proxmox força.
            </p>
            <p>Serviços da VM ficam fora do ar até ela ser ligada de novo. Os dados no disco são mantidos.</p>
          </>
        }
        confirmLabel="Desligar"
        danger
        busy={power.isPending}
        onConfirm={() => power.mutate('shutdown')}
        onCancel={() => setConfirm(false)}
      />
    </>
  );
}

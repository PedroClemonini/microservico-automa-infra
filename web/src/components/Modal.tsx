import type { ReactNode } from 'react';
import { Button, Dialog } from '@cloudflare/kumo';
import { XIcon } from '@phosphor-icons/react';

interface ModalProps {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
  footer?: ReactNode;
  size?: 'sm' | 'base' | 'lg' | 'xl';
}

/** Diálogo do Kumo com cabeçalho, corpo rolável e rodapé de ações. */
export function Modal({ open, title, onClose, children, footer, size = 'lg' }: ModalProps) {
  return (
    <Dialog.Root open={open} onOpenChange={(next) => !next && onClose()}>
      <Dialog size={size} className="flex max-h-[calc(100vh-40px)] flex-col p-0">
        <div className="flex items-center justify-between gap-4 border-b border-kumo-line px-5 py-4">
          <Dialog.Title className="text-lg font-semibold">{title}</Dialog.Title>
          <Dialog.Close
            aria-label="Fechar"
            render={(props) => <Button {...props} variant="ghost" shape="square" size="sm" icon={<XIcon />} aria-label="Fechar" />}
          />
        </div>
        <div className="overflow-auto px-5 py-4">{children}</div>
        {footer && <div className="flex justify-end gap-2 border-t border-kumo-line px-5 py-3">{footer}</div>}
      </Dialog>
    </Dialog.Root>
  );
}

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  message: ReactNode;
  confirmLabel: string;
  danger?: boolean;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export function ConfirmDialog({ open, title, message, confirmLabel, danger, busy, onConfirm, onCancel }: ConfirmDialogProps) {
  return (
    <Dialog.Root open={open} onOpenChange={(next) => !next && !busy && onCancel()}>
      <Dialog size="base" className="p-6">
        <Dialog.Title className="mb-3 text-lg font-semibold">{title}</Dialog.Title>
        <Dialog.Description render={<div />} className="space-y-2.5 text-kumo-subtle">
          {message}
        </Dialog.Description>
        <div className="mt-6 flex justify-end gap-2">
          <Button onClick={onCancel} disabled={busy}>
            Cancelar
          </Button>
          <Button variant={danger ? 'destructive' : 'primary'} loading={busy} onClick={onConfirm}>
            {confirmLabel}
          </Button>
        </div>
      </Dialog>
    </Dialog.Root>
  );
}

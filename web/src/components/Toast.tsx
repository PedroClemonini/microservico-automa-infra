import { useMemo } from 'react';
import { useKumoToastManager } from '@cloudflare/kumo';

interface ToastApi {
  success: (message: string) => void;
  error: (message: string) => void;
  info: (message: string) => void;
}

/** Atalho sobre o Toasty do Kumo (o <Toasty> fica em main.tsx). */
export function useToast(): ToastApi {
  const manager = useKumoToastManager();
  return useMemo(
    () => ({
      success: (title: string) => manager.add({ title, variant: 'success' }),
      error: (title: string) => manager.add({ title, variant: 'error', timeout: 7000 }),
      info: (title: string) => manager.add({ title, variant: 'info' }),
    }),
    [manager],
  );
}

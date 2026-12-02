import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { Client } from '@stomp/stompjs';
import { useQueryClient } from '@tanstack/react-query';
import { useSession } from '../auth/AuthContext';
import type { Application, DeploymentOperation } from '../types';

/**
 * Conexão STOMP com o app-service. O backend envia apenas para o dono da aplicação:
 *  - /user/queue/deploy-progress : { applicationId, deploymentId, operation, progress, status, message }
 *  - /user/queue/deploy-log      : { applicationId, deploymentId, line }
 *  - /user/queue/deploy-status   : ApplicationResponse final
 */

export interface LiveOperation {
  applicationId: number;
  deploymentId: number;
  operation: DeploymentOperation;
  progress: number;
  status: string;
  message: string;
  lines: string[];
  finished: boolean;
}

interface ProgressEvent {
  applicationId: number;
  deploymentId: number;
  operation: DeploymentOperation;
  progress: number;
  status: string;
  message: string;
}

interface LogEvent {
  applicationId: number;
  deploymentId: number;
  line: string;
}

interface RealtimeContextValue {
  connected: boolean;
  operations: Record<number, LiveOperation>;
}

const MAX_LINES = 5000;

const RealtimeContext = createContext<RealtimeContextValue>({ connected: false, operations: {} });

function websocketUrl(): string {
  const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws';
  return `${protocol}://${window.location.host}/ws`;
}

type Operations = Record<number, LiveOperation>;

/** Garante uma operação para (app, execução); uma execução nova substitui a anterior. */
function update(
  prev: Operations,
  applicationId: number,
  deploymentId: number,
  change: (op: LiveOperation) => LiveOperation,
): Operations {
  const current = prev[applicationId];
  const base: LiveOperation =
    current && current.deploymentId === deploymentId
      ? current
      : {
          applicationId,
          deploymentId,
          operation: 'DEPLOY',
          progress: 0,
          status: '',
          message: 'Iniciando...',
          lines: [],
          finished: false,
        };
  return { ...prev, [applicationId]: change(base) };
}

export function RealtimeProvider({ children }: { children: ReactNode }) {
  const session = useSession();
  const queryClient = useQueryClient();
  const [connected, setConnected] = useState(false);
  const [operations, setOperations] = useState<Operations>({});

  useEffect(() => {
    const client = new Client({
      brokerURL: websocketUrl(),
      connectHeaders: { Authorization: `Bearer ${session.token}` },
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
    });

    client.onConnect = () => {
      setConnected(true);

      client.subscribe('/user/queue/deploy-progress', (message) => {
        const event = JSON.parse(message.body) as ProgressEvent;
        setOperations((prev) =>
          update(prev, event.applicationId, event.deploymentId, (op) => ({
            ...op,
            operation: event.operation,
            progress: event.progress,
            status: event.status,
            message: event.message,
            finished: event.progress >= 100 || event.progress < 0,
          })),
        );
      });

      client.subscribe('/user/queue/deploy-log', (message) => {
        const event = JSON.parse(message.body) as LogEvent;
        setOperations((prev) =>
          update(prev, event.applicationId, event.deploymentId, (op) => {
            const lines = op.lines.length >= MAX_LINES ? op.lines.slice(-MAX_LINES + 1) : op.lines.slice();
            lines.push(event.line);
            return { ...op, lines };
          }),
        );
      });

      client.subscribe('/user/queue/deploy-status', (message) => {
        const app = JSON.parse(message.body) as Application;
        queryClient.setQueryData(['application', app.id], app);
        void queryClient.invalidateQueries({ queryKey: ['applications'] });
        void queryClient.invalidateQueries({ queryKey: ['deployments', app.id] });
        setOperations((prev) =>
          prev[app.id] ? { ...prev, [app.id]: { ...prev[app.id], finished: true } } : prev,
        );
      });
    };

    client.onWebSocketClose = () => setConnected(false);
    client.onStompError = () => setConnected(false);
    client.activate();

    return () => {
      setConnected(false);
      void client.deactivate();
    };
  }, [session.token, queryClient]);

  const value = useMemo(() => ({ connected, operations }), [connected, operations]);
  return <RealtimeContext.Provider value={value}>{children}</RealtimeContext.Provider>;
}

export function useRealtime(): RealtimeContextValue {
  return useContext(RealtimeContext);
}

export function useLiveOperation(applicationId: number): LiveOperation | undefined {
  return useContext(RealtimeContext).operations[applicationId];
}

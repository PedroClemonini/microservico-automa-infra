import { useCallback, useEffect, useRef, useState } from 'react';
import { Banner, Button } from '@cloudflare/kumo';
import { PlugsConnectedIcon, PlugsIcon, TerminalWindowIcon, WarningCircleIcon } from '@phosphor-icons/react';
import { Terminal } from '@xterm/xterm';
import { FitAddon } from '@xterm/addon-fit';
import '@xterm/xterm/css/xterm.css';
import { errorMessage } from '../../api/client';
import { applicationsApi } from '../../api/endpoints';
import { EmptyState } from '../../components/ui';
import type { Application } from '../../types';

type State = 'idle' | 'connecting' | 'connected' | 'closed';

/**
 * Terminal da VM no navegador. O app-service confere a permissão e devolve um bilhete de uso único; o WebSocket
 * /terminal/ws vai até o terminal-service, que entra na VM como o usuário da aplicação com um certificado SSH
 * de poucos minutos.
 */
export function TerminalTab({ app }: { app: Application }) {
  const ready = app.status === 'DEPLOYED' && !!app.ipAddress && app.managementEnabled;
  if (!ready) {
    return (
      <EmptyState
        title="Terminal indisponível"
        description={
          !app.managementEnabled && app.status === 'DEPLOYED'
            ? 'Esta VM foi criada antes do gerenciamento por Ansible. Recrie a infraestrutura para usar o terminal.'
            : 'O terminal abre quando a aplicação está implantada e a VM tem IP.'
        }
      />
    );
  }
  return <TerminalView app={app} />;
}

function TerminalView({ app }: { app: Application }) {
  const box = useRef<HTMLDivElement>(null);
  const term = useRef<Terminal | null>(null);
  const fit = useRef<FitAddon | null>(null);
  const socket = useRef<WebSocket | null>(null);
  const [state, setState] = useState<State>('idle');
  const [error, setError] = useState<string | null>(null);

  // Terminal criado uma vez; a conexão é aberta/fechada pelos botões
  useEffect(() => {
    const terminal = new Terminal({
      cursorBlink: true,
      fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace',
      fontSize: 13,
      scrollback: 5000,
      theme: { background: '#0f1115', foreground: '#e6e6e6' },
    });
    const fitAddon = new FitAddon();
    terminal.loadAddon(fitAddon);
    terminal.open(box.current!);
    fitAddon.fit();
    terminal.writeln('\x1b[2mClique em Conectar para abrir um shell na VM.\x1b[0m');
    term.current = terminal;
    fit.current = fitAddon;

    const input = terminal.onData((data) => {
      const ws = socket.current;
      if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: 'input', data }));
    });
    const resize = terminal.onResize(({ cols, rows }) => {
      const ws = socket.current;
      if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: 'resize', cols, rows }));
    });
    const observer = new ResizeObserver(() => fitAddon.fit());
    observer.observe(box.current!);

    return () => {
      observer.disconnect();
      input.dispose();
      resize.dispose();
      socket.current?.close();
      socket.current = null;
      terminal.dispose();
    };
  }, []);

  const connect = useCallback(async () => {
    const terminal = term.current!;
    setError(null);
    setState('connecting');
    socket.current?.close();
    terminal.reset();
    terminal.writeln(`\x1b[2mAbrindo terminal em ${app.sshUser}@${app.ipAddress}...\x1b[0m`);
    let ticket: string;
    try {
      ticket = (await applicationsApi.terminal(app.id)).ticket;
    } catch (err) {
      setError(errorMessage(err));
      setState('closed');
      return;
    }
    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const query = new URLSearchParams({ ticket, cols: String(terminal.cols), rows: String(terminal.rows) });
    const ws = new WebSocket(`${protocol}://${window.location.host}/terminal/ws?${query}`);
    ws.binaryType = 'arraybuffer';
    socket.current = ws;

    ws.onmessage = (event) => {
      if (event.data instanceof ArrayBuffer) {
        terminal.write(new Uint8Array(event.data));
        return;
      }
      let msg: { type?: string; message?: string };
      try {
        msg = JSON.parse(event.data as string);
      } catch {
        return;
      }
      if (msg.type === 'status' && msg.message === 'connected') {
        setState('connected');
        terminal.focus();
      } else if (msg.type === 'error') {
        setError(msg.message ?? 'Falha no terminal.');
      } else if (msg.type === 'exit') {
        terminal.writeln(`\r\n\x1b[2m${msg.message ?? 'Sessão encerrada.'}\x1b[0m`);
      }
    };
    ws.onclose = () => {
      if (socket.current === ws) socket.current = null;
      setState('closed');
    };
  }, [app.id, app.ipAddress, app.sshUser]);

  const disconnect = () => socket.current?.close();

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2 text-sm text-kumo-subtle">
          <TerminalWindowIcon size={18} />
          <span>
            <span className="font-mono">{app.sshUser}@{app.ipAddress}</span>
            {state === 'connected' && ' · conectado'}
            {state === 'connecting' && ' · conectando...'}
            {state === 'closed' && ' · desconectado'}
          </span>
        </div>
        {state === 'connected' || state === 'connecting' ? (
          <Button icon={<PlugsIcon />} onClick={disconnect}>Desconectar</Button>
        ) : (
          <Button variant="primary" icon={<PlugsConnectedIcon />} onClick={() => void connect()}>
            {state === 'closed' ? 'Reconectar' : 'Conectar'}
          </Button>
        )}
      </div>
      {error && <Banner variant="error" icon={<WarningCircleIcon weight="fill" />} description={error} />}
      <div className="overflow-hidden rounded-lg border border-kumo-line bg-[#0f1115] p-2">
        <div ref={box} className="h-[60vh] min-h-[320px] w-full" />
      </div>
      <p className="text-xs text-kumo-subtle">
        Você entra como <span className="font-mono">{app.sshUser}</span> (com sudo). O acesso usa um certificado temporário
        e é registrado. A sessão fecha após 30 minutos sem digitação.
      </p>
    </div>
  );
}

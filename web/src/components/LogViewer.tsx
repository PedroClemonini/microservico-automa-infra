import { useEffect, useRef } from 'react';

/** Console de log com rolagem automática enquanto o usuário estiver no fim. */
export function LogViewer({ lines, emptyText = 'Sem saída ainda.' }: { lines: string[]; emptyText?: string }) {
  const ref = useRef<HTMLPreElement>(null);
  const stickToBottom = useRef(true);

  useEffect(() => {
    const el = ref.current;
    if (el && stickToBottom.current) el.scrollTop = el.scrollHeight;
  }, [lines]);

  return (
    <pre
      ref={ref}
      className="log-viewer"
      onScroll={(e) => {
        const el = e.currentTarget;
        stickToBottom.current = el.scrollHeight - el.scrollTop - el.clientHeight < 24;
      }}
    >
      {lines.length ? lines.join('\n') : <span className="text-[#7d8aa3]">{emptyText}</span>}
    </pre>
  );
}

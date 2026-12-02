import type { ClipboardEvent } from 'react';
import { Button, Input } from '@cloudflare/kumo';
import { ArrowDownIcon, ArrowUpIcon, PlusIcon, XIcon } from '@phosphor-icons/react';

interface Props {
  id: string;
  value: string[];
  onChange: (value: string[]) => void;
}

/**
 * Edita a lista de comandos de um recurso (codeSnippet). Cada linha vira uma linha de um script
 * bash (set -euo pipefail) que o Ansible roda como root na VM, na ordem.
 */
export function CommandListEditor({ id, value, onChange }: Props) {
  const rows = value.length ? value : [''];

  const set = (index: number, text: string) => onChange(rows.map((r, i) => (i === index ? text : r)));
  const remove = (index: number) => onChange(rows.filter((_, i) => i !== index));
  const move = (index: number, delta: number) => {
    const target = index + delta;
    if (target < 0 || target >= rows.length) return;
    const next = rows.slice();
    [next[index], next[target]] = [next[target], next[index]];
    onChange(next);
  };

  // Colar várias linhas de uma vez cria um comando por linha
  const onPaste = (index: number, e: ClipboardEvent<HTMLInputElement>) => {
    const text = e.clipboardData.getData('text');
    if (!text.includes('\n')) return;
    e.preventDefault();
    const pasted = text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
    const next = rows.slice();
    next.splice(index, rows[index].trim() ? 0 : 1, ...pasted);
    onChange(next);
  };

  return (
    <div className="flex flex-col items-start gap-1.5" id={id}>
      {rows.map((row, index) => (
        <div className="flex w-full items-center gap-1" key={index}>
          <span className="mr-1 w-6 shrink-0 text-right font-mono text-xs text-kumo-subtle">{index + 1}</span>
          <Input
            className="flex-1 font-mono text-sm"
            value={row}
            placeholder="ex.: apt-get install -y nginx"
            aria-label={`Comando ${index + 1}`}
            passwordManagerIgnore
            onChange={(e) => set(index, e.target.value)}
            onPaste={(e) => onPaste(index, e)}
          />
          <Button variant="ghost" shape="square" size="sm" icon={<ArrowUpIcon />} aria-label="Subir" disabled={index === 0} onClick={() => move(index, -1)} />
          <Button
            variant="ghost"
            shape="square"
            size="sm"
            icon={<ArrowDownIcon />}
            aria-label="Descer"
            disabled={index === rows.length - 1}
            onClick={() => move(index, 1)}
          />
          <Button
            variant="ghost"
            shape="square"
            size="sm"
            icon={<XIcon />}
            aria-label="Remover"
            disabled={rows.length === 1 && !row}
            onClick={() => remove(index)}
          />
        </div>
      ))}
      <Button size="sm" icon={<PlusIcon />} className="ml-7" onClick={() => onChange([...rows, ''])}>
        Adicionar comando
      </Button>
    </div>
  );
}

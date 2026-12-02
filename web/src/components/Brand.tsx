/** Símbolo da marca (o mesmo do ícone da aba, public/favicon.svg). */
export function BrandMark({ className = 'size-8' }: { className?: string }) {
  return <img src="/favicon.svg" alt="" aria-hidden className={className} />;
}

/** Logo completa: símbolo + "Infra Flow" (public/logo.png). */
export function BrandLogo({ className = 'h-8 w-auto' }: { className?: string }) {
  return <img src="/logo.png" alt="Infra Flow" className={className} />;
}

import qrcode from 'qrcode-generator';

// QR Code real (pode ser lido pela câmera do celular).
// logo: imagem no centro (usa correção de erro alta, 'H', para continuar legível)
export function QR({ texto, tamanho = 180, claro = '#FFFFFF', escuro = '#111214', titulo, logo }) {
  const q = qrcode(0, logo ? 'H' : 'M');
  q.addData(texto);
  q.make();
  const n = q.getModuleCount();
  const m = 2; // margem
  let d = '';
  for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) if (q.isDark(y, x)) d += `M${x + m} ${y + m}h1v1h-1z`;
  return (
    <svg width={tamanho} height={tamanho} viewBox={`0 0 ${n + m * 2} ${n + m * 2}`} role="img" aria-label={titulo || 'QR Code'} shapeRendering="crispEdges" style={{ borderRadius: 10, flex: 'none' }}>
      <rect width="100%" height="100%" fill={claro} />
      <path d={d} fill={escuro} />
      {logo && (() => { const t = n + m * 2; const l = Math.round(n * 0.26); const p = (t - l) / 2; return (<>
        <circle cx={t / 2} cy={t / 2} r={l / 2 + 0.8} fill={claro} />
        <image href={logo} x={p} y={p} width={l} height={l} />
      </>); })()}
    </svg>
  );
}

// Endereço público do sistema + rota. Na Vercel vira algo como https://bar24horas.vercel.app/#mesa-m5
export function linkPublico(rota) {
  const base = window.location.href.split('#')[0];
  return base + '#' + rota;
}

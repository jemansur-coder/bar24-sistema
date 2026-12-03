// Ícones do menu lateral (traço 24×24, desenhados para o sistema). Cada ícone tem uma parte
// com classe "ia" que ganha movimento quando o mouse passa no item (ver .nav:hover .ia no CSS).
const P = { fill: 'none', stroke: 'currentColor', strokeWidth: 1.8, strokeLinecap: 'round', strokeLinejoin: 'round' };

const DESENHOS = {
  // Dashboard: blocos que "respiram"
  '': (
    <>
      <rect x="3" y="3" width="7.5" height="9" rx="2" />
      <rect className="ia ia-pop" x="13.5" y="3" width="7.5" height="5.5" rx="2" fill="currentColor" fillOpacity=".18" />
      <rect x="13.5" y="11.5" width="7.5" height="9.5" rx="2" />
      <rect className="ia ia-pop" x="3" y="15" width="7.5" height="6" rx="2" fill="currentColor" fillOpacity=".18" />
    </>
  ),
  // Frente de caixa: máquina com cupom saindo
  caixa: (
    <>
      <path className="ia ia-sobe" d="M8 3h8v5H8z" fill="currentColor" fillOpacity=".18" />
      <path d="M4 10h16l1 10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z" />
      <path d="M7 14h2M11 14h2M15 14h2M7 17.5h10" />
    </>
  ),
  // Mapa do salão: mesas e cadeiras
  salao: (
    <>
      <rect x="3" y="3" width="18" height="18" rx="3" />
      <circle className="ia ia-pop" cx="9" cy="9" r="2.3" fill="currentColor" fillOpacity=".18" />
      <rect className="ia ia-pop" x="13" y="13" width="5" height="5" rx="1.2" fill="currentColor" fillOpacity=".18" />
      <path d="M15.5 6.5v3M7 15.5h3" />
    </>
  ),
  // Turno e caixa: relógio com ponteiro girando
  turno: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path className="ia ia-gira" d="M12 12V6.5" />
      <path d="M12 12l3.5 2" />
    </>
  ),
  // Garçom: bandeja com cúpula
  garcom: (
    <>
      <path d="M3 18h18" />
      <path className="ia ia-sobe" d="M5 15a7 7 0 0 1 14 0z" fill="currentColor" fillOpacity=".18" />
      <path d="M12 6.5V8M10.5 6.5h3M6 21h12" />
    </>
  ),
  // Cozinha: chapéu de chef
  cozinha: (
    <>
      <path className="ia ia-balanca" d="M7 14a4 4 0 0 1-.6-7.9A5 5 0 0 1 17.6 6 4 4 0 0 1 17 14z" fill="currentColor" fillOpacity=".18" />
      <path d="M7 14v6h10v-6M7 17h10" />
    </>
  ),
  // Jogos: bola 8 girando
  jogos: (
    <>
      <circle cx="12" cy="12" r="9" />
      <g className="ia ia-gira">
        <circle cx="12" cy="10" r="3.6" fill="currentColor" fillOpacity=".18" />
        <path d="M12 8.6v2.8" />
      </g>
    </>
  ),
  // Telas da parede: TV com sinal
  parede: (
    <>
      <rect x="2.5" y="4" width="19" height="13" rx="2" />
      <path d="M8 21h8M12 17v4" />
      <path className="ia ia-pisca" d="M8.5 10.5l2.5 2 4.5-4.5" />
    </>
  ),
  // Mesas e QR Codes
  qrcodes: (
    <>
      <rect x="3" y="3" width="7" height="7" rx="1.5" />
      <rect x="14" y="3" width="7" height="7" rx="1.5" />
      <rect x="3" y="14" width="7" height="7" rx="1.5" />
      <path className="ia ia-pisca" d="M14 14h3v3h-3zM20 14v.01M20 20h-3M20 17v3M14 20h.01" />
      <path className="ia ia-varre" d="M2 12h20" />
    </>
  ),
  // Produtos e cardápio: livro de cardápio
  produtos: (
    <>
      <path d="M5 3.5h11a3 3 0 0 1 3 3V20a.5.5 0 0 1-.5.5H5z" />
      <path className="ia ia-pop" d="M9 8.5h6M9 12h6M9 15.5h3.5" />
      <path d="M5 3.5v17" />
    </>
  ),
  // Anúncios: megafone com ondas
  anuncios: (
    <>
      <path d="M3 10v4a1 1 0 0 0 1 1h3l6 4V5L7 9H4a1 1 0 0 0-1 1z" fill="currentColor" fillOpacity=".18" />
      <path className="ia ia-onda" d="M17 9a4 4 0 0 1 0 6M19.5 6.5a7.5 7.5 0 0 1 0 11" />
    </>
  ),
  // Estoque e compras: caixas empilhadas
  estoque: (
    <>
      <rect x="3" y="12" width="8" height="8" rx="1.2" />
      <rect x="13" y="12" width="8" height="8" rx="1.2" />
      <rect className="ia ia-cai" x="8" y="3.5" width="8" height="7" rx="1.2" fill="currentColor" fillOpacity=".18" />
    </>
  ),
  // Fornecedores: caminhão andando
  fornecedores: (
    <g className="ia ia-anda">
      <path d="M2.5 6h11v10h-11z" fill="currentColor" fillOpacity=".18" />
      <path d="M13.5 9.5h4l3 3.5V16h-7" />
      <circle cx="6.5" cy="17.5" r="1.8" />
      <circle cx="16.5" cy="17.5" r="1.8" />
    </g>
  ),
  // Clientes e fiado
  clientes: (
    <>
      <circle cx="9" cy="8" r="3.5" />
      <path d="M2.5 20a6.5 6.5 0 0 1 13 0" />
      <g className="ia ia-pop">
        <circle cx="17" cy="9" r="2.6" fill="currentColor" fillOpacity=".18" />
        <path d="M17.5 14.2A5.5 5.5 0 0 1 21.5 20" />
      </g>
    </>
  ),
  // Financeiro e notas: carteira com moeda
  financeiro: (
    <>
      <path d="M4 7h15a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h11" />
      <circle className="ia ia-pop" cx="16.5" cy="13.5" r="1.8" fill="currentColor" fillOpacity=".35" />
    </>
  ),
  // Relatório do dia: gráfico subindo
  relatorio: (
    <>
      <path d="M3 3v18h18" />
      <path className="ia ia-traca" d="M7 15l3.5-4 3 2.5L20 7" />
      <path d="M16 7h4v4" />
    </>
  ),
  // Usuários: escudo com pessoa
  usuarios: (
    <>
      <path d="M12 2.8l7.5 3v5.5c0 4.7-3.2 8.3-7.5 9.9-4.3-1.6-7.5-5.2-7.5-9.9V5.8z" fill="currentColor" fillOpacity=".12" />
      <g className="ia ia-pop">
        <circle cx="12" cy="10" r="2.4" />
        <path d="M8.5 16a3.8 3.8 0 0 1 7 0" />
      </g>
    </>
  ),
  // extras usados no rodapé do menu
  sair: (
    <>
      <path d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3" />
      <path className="ia ia-anda" d="M10 17l-5-5 5-5M5 12h11" />
    </>
  ),
  menu: <path d="M4 7h16M4 12h16M4 17h10" />,
};

export function Icone({ nome, tamanho = 22 }) {
  return (
    <svg className="ico" width={tamanho} height={tamanho} viewBox="0 0 24 24" {...P} aria-hidden="true">
      {DESENHOS[nome] || DESENHOS['']}
    </svg>
  );
}

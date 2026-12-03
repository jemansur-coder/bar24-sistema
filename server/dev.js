// Servidor local para testar vários aparelhos na mesma rede sem a Vercel:
//   npm run build && node server/dev.js        (abre em http://<ip-do-computador>:5180)
// Usa o banco de DATABASE_URL se existir; senão grava em .dados/estado.json.
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import estado from '../api/estado.js';
import acao from '../api/acao.js';
import login from '../api/login.js';
import garcom from '../api/garcom.js';
import ipLink from '../api/infinitepay/link.js';
import ipWebhook from '../api/infinitepay/webhook.js';
import ipRetorno from '../api/infinitepay/retorno.js';
import cardapio from '../api/cardapio.js';

const PORTA = Number(process.env.PORT || 5180);
const DIST = path.resolve('dist');
const ROTAS = { '/api/estado': estado, '/api/acao': acao, '/api/login': login, '/api/garcom': garcom, '/api/cardapio': cardapio,
  '/api/infinitepay/link': ipLink, '/api/infinitepay/webhook': ipWebhook, '/api/infinitepay/retorno': ipRetorno };
const TIPOS = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.png': 'image/png', '.jpg': 'image/jpeg', '.webp': 'image/webp', '.json': 'application/json', '.mp3': 'audio/mpeg' };

http.createServer((req, res) => {
  const p = new URL(req.url, 'http://x').pathname;
  if (ROTAS[p]) return ROTAS[p](req, res);
  let arq = path.join(DIST, decodeURIComponent(p));
  if (!arq.startsWith(DIST)) { res.statusCode = 403; return res.end(); }
  if (!fs.existsSync(arq) || fs.statSync(arq).isDirectory()) arq = path.join(DIST, 'index.html');
  res.setHeader('Content-Type', TIPOS[path.extname(arq)] || 'application/octet-stream');
  fs.createReadStream(arq).pipe(res);
}).listen(PORTA, () => console.log('Bar 24 Horas em http://localhost:' + PORTA));

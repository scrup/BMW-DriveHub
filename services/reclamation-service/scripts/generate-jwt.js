import { randomUUID } from 'node:crypto';
import jwt from 'jsonwebtoken';
import { Role, isRoleValide } from '../src/domain/enums/Role.js';
import { loadConfig } from '../src/infrastructure/config/env.js';

function parseArgs(argv) {
  const args = {};
  for (let i = 0; i < argv.length; i += 1) {
    const token = argv[i];
    if (token.startsWith('--')) {
      const key = token.slice(2);
      const next = argv[i + 1];
      if (next && !next.startsWith('--')) {
        args[key] = next;
        i += 1;
      } else {
        args[key] = true;
      }
    }
  }
  return args;
}

const args = parseArgs(process.argv.slice(2));
const role = String(args.role || Role.CLIENT).toUpperCase();

if (!isRoleValide(role)) {
  console.error(`Rôle invalide "${role}". Valeurs acceptées : CLIENT, CUSTOMER, AGENT, ADMIN`);
  process.exit(1);
}

const config = loadConfig();
const userId = args.id || randomUUID();
const secret = args.secret || config.jwt.secret;
const expiresIn = args.expiresIn || '24h';

const payload = {
  sub: userId,
  role,
  ...(args.name ? { name: args.name } : {}),
  ...(args.email ? { email: args.email } : {}),
};

const signOptions = {
  algorithm: 'HS256',
  expiresIn,
};
if (config.jwt.issuer) signOptions.issuer = config.jwt.issuer;
if (config.jwt.audience) signOptions.audience = config.jwt.audience;

const token = jwt.sign(payload, secret, signOptions);

console.log(JSON.stringify({
  userId,
  role,
  expiresIn,
  token,
  authorizationHeader: `Bearer ${token}`,
}, null, 2));

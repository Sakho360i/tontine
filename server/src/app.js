import express from 'express';
import helmet from 'helmet';
import cors from 'cors';
import { rateLimit } from 'express-rate-limit';
import { authRouter, exigerAuth } from './auth.js';
import { tontinesRouter } from './tontines.js';
import { errorHandler } from './errors.js';

export function createApp({ pool, jwtSecret, paiements, limiteRequetes = true }) {
  const app = express();
  app.set('trust proxy', 1); // derrière le proxy de Render
  app.use(helmet());
  app.use(cors());
  app.use(express.json({ limit: '20kb' }));

  app.get('/health', (_req, res) => res.json({ ok: true }));

  const limiteAuth = limiteRequetes
    ? rateLimit({ windowMs: 15 * 60_000, limit: 30, standardHeaders: 'draft-8', legacyHeaders: false,
        message: { erreur: 'Trop de requêtes, réessayez plus tard', code: 'LIMITE' } })
    : (_req, _res, next) => next();

  app.use('/api/auth', limiteAuth, authRouter({ pool, jwtSecret }));

  const auth = exigerAuth({ pool, jwtSecret });
  app.get('/api/moi', auth, (req, res) => res.json(req.utilisateur));
  app.use('/api/tontines', auth, tontinesRouter({ pool, paiements }));

  app.use((_req, res) => res.status(404).json({ erreur: 'Route introuvable', code: 'NON_TROUVE' }));
  app.use(errorHandler);
  return app;
}

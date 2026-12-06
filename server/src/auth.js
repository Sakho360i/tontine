import { Router } from 'express';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { z } from 'zod';
import { ApiError, valider } from './errors.js';

const MAX_ECHECS = 5;
const DUREE_BLOCAGE_MIN = 15;
const HASH_FACTICE = bcrypt.hashSync('pin-factice', 10);

/** Normalise un numéro sénégalais en +2217XXXXXXXX ; renvoie null s'il est invalide. */
export function normaliserTelephone(brut) {
  const chiffres = String(brut ?? '').replace(/[\s.\-()]/g, '');
  const m = chiffres.match(/^(?:\+221|00221|221)?(7[05678]\d{7})$/);
  return m ? `+221${m[1]}` : null;
}

const telephone = z.string().transform((v, ctx) => {
  const n = normaliserTelephone(v);
  if (!n) {
    ctx.addIssue({ code: 'custom', message: 'numéro sénégalais invalide (ex : 77 123 45 67)' });
    return z.NEVER;
  }
  return n;
});
const pin = z.string().regex(/^\d{4,6}$/, 'le code PIN doit contenir 4 à 6 chiffres');

const schemaInscription = z.object({
  telephone,
  nom: z.string().trim().min(2, 'au moins 2 caractères').max(80),
  pin,
});
const schemaConnexion = z.object({ telephone, pin: z.string().min(1, 'obligatoire') });

const publicUtilisateur = (u) => ({ id: u.id, telephone: u.telephone, nom: u.nom });

export function authRouter({ pool, jwtSecret }) {
  const router = Router();
  const signer = (u) => jwt.sign({ sub: String(u.id) }, jwtSecret, { expiresIn: '30d' });

  router.post('/inscription', async (req, res) => {
    const d = valider(schemaInscription, req.body);
    if (['0000', '1234', '123456', '000000', '1111'].includes(d.pin)) {
      throw new ApiError(400, 'pin : ce code PIN est trop facile à deviner', 'INVALIDE');
    }
    const existe = await pool.query('SELECT id FROM utilisateurs WHERE telephone = $1', [d.telephone]);
    if (existe.rows.length) throw new ApiError(409, 'Ce numéro a déjà un compte', 'CONFLIT');
    const hash = await bcrypt.hash(d.pin, 10);
    const { rows } = await pool.query(
      'INSERT INTO utilisateurs (telephone, nom, pin_hash) VALUES ($1, $2, $3) RETURNING id, telephone, nom',
      [d.telephone, d.nom, hash],
    );
    res.status(201).json({ token: signer(rows[0]), utilisateur: publicUtilisateur(rows[0]) });
  });

  router.post('/connexion', async (req, res) => {
    const d = valider(schemaConnexion, req.body);
    const { rows } = await pool.query('SELECT * FROM utilisateurs WHERE telephone = $1', [d.telephone]);
    const u = rows[0];
    const echec = () => new ApiError(401, 'Numéro ou code PIN incorrect', 'IDENTIFIANTS');
    if (!u) {
      await bcrypt.compare(d.pin, HASH_FACTICE); // même durée de réponse qu'un vrai compte
      throw echec();
    }
    if (u.bloque_jusqua && new Date(u.bloque_jusqua) > new Date()) {
      throw new ApiError(429, `Trop de tentatives. Réessayez dans ${DUREE_BLOCAGE_MIN} minutes.`, 'BLOQUE');
    }
    const ok = await bcrypt.compare(d.pin, u.pin_hash);
    if (!ok) {
      const echecs = u.echecs_connexion + 1;
      const bloque = echecs >= MAX_ECHECS ? new Date(Date.now() + DUREE_BLOCAGE_MIN * 60_000) : null;
      await pool.query('UPDATE utilisateurs SET echecs_connexion = $1, bloque_jusqua = $2 WHERE id = $3', [
        bloque ? 0 : echecs,
        bloque,
        u.id,
      ]);
      throw echec();
    }
    await pool.query('UPDATE utilisateurs SET echecs_connexion = 0, bloque_jusqua = NULL WHERE id = $1', [u.id]);
    res.json({ token: signer(u), utilisateur: publicUtilisateur(u) });
  });

  return router;
}

/** Middleware : exige un jeton valide et place l'utilisateur dans req.utilisateur. */
export function exigerAuth({ pool, jwtSecret }) {
  return async (req, _res, next) => {
    const entete = req.get('authorization') ?? '';
    const [type, token] = entete.split(' ');
    if (type !== 'Bearer' || !token) return next(new ApiError(401, 'Connexion requise', 'NON_CONNECTE'));
    let payload;
    try {
      payload = jwt.verify(token, jwtSecret);
    } catch {
      return next(new ApiError(401, 'Session expirée, reconnectez-vous', 'NON_CONNECTE'));
    }
    const { rows } = await pool.query('SELECT id, telephone, nom FROM utilisateurs WHERE id = $1', [
      Number(payload.sub),
    ]);
    if (!rows[0]) return next(new ApiError(401, 'Compte introuvable', 'NON_CONNECTE'));
    req.utilisateur = rows[0];
    next();
  };
}

export class ApiError extends Error {
  constructor(status, message, code = undefined) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export const nonTrouve = (msg = 'Ressource introuvable') => new ApiError(404, msg, 'NON_TROUVE');
export const interdit = (msg = 'Action non autorisée') => new ApiError(403, msg, 'INTERDIT');
export const conflit = (msg) => new ApiError(409, msg, 'CONFLIT');
export const invalide = (msg) => new ApiError(400, msg, 'INVALIDE');

/** Valide `data` avec un schéma zod ; lève une erreur 400 lisible en cas d'échec. */
export function valider(schema, data) {
  const r = schema.safeParse(data ?? {});
  if (!r.success) {
    const issue = r.error.issues[0];
    const champ = issue.path.join('.') || 'requête';
    throw invalide(`${champ} : ${issue.message}`);
  }
  return r.data;
}

export function errorHandler(err, req, res, _next) {
  if (err instanceof ApiError) {
    return res.status(err.status).json({ erreur: err.message, code: err.code });
  }
  if (err?.type === 'entity.parse.failed') {
    return res.status(400).json({ erreur: 'JSON invalide', code: 'INVALIDE' });
  }
  // Violation de contrainte d'unicité PostgreSQL
  if (err?.code === '23505') {
    return res.status(409).json({ erreur: 'Cet enregistrement existe déjà', code: 'CONFLIT' });
  }
  console.error(err);
  return res.status(500).json({ erreur: 'Erreur interne du serveur', code: 'ERREUR_INTERNE' });
}

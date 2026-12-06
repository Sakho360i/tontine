import { Router } from 'express';
import { randomInt } from 'node:crypto';
import { z } from 'zod';
import { withTransaction } from './db.js';
import { conflit, interdit, invalide, nonTrouve, valider } from './errors.js';

// ---------- Validation ----------

const schemaCreation = z.object({
  nom: z.string().trim().min(2, 'au moins 2 caractères').max(80),
  montant: z.number().int('nombre entier de FCFA').min(500, 'minimum 500 FCFA').max(10_000_000, 'maximum 10 000 000 FCFA'),
  frequence: z.enum(['hebdomadaire', 'mensuelle']),
  maxMembres: z.number().int().min(2, 'au moins 2 membres').max(50, '50 membres maximum'),
});
const schemaRejoindre = z.object({ code: z.string().trim().min(4).max(12) });
const schemaDemarrage = z.object({
  ordre: z.enum(['tirage', 'inscription']).default('tirage'),
  dateDebut: z
    .string()
    .regex(/^\d{4}-\d{2}-\d{2}$/, 'format AAAA-MM-JJ')
    .refine((s) => !Number.isNaN(Date.parse(`${s}T00:00:00Z`)), 'date invalide')
    .optional(),
});
const schemaCotisation = z.object({ methode: z.enum(['wave', 'orange_money', 'especes']) });
const schemaVersement = z.object({ methode: z.enum(['wave', 'orange_money', 'especes']).default('wave') });
const idParam = z.coerce.number().int().positive();

// ---------- Utilitaires ----------

const ALPHABET_CODE = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; // sans 0/O/1/I ambigus
function genererCode() {
  let code = '';
  for (let i = 0; i < 6; i++) code += ALPHABET_CODE[randomInt(ALPHABET_CODE.length)];
  return code;
}

/** Date SQL -> "AAAA-MM-JJ" (le pilote peut renvoyer une chaîne ou un objet Date). */
const jour = (v) => (v instanceof Date ? v.toISOString().slice(0, 10) : v ?? null);

const aujourdhui = () => new Date().toISOString().slice(0, 10);

/** Date de l'échéance n (0 = première) à partir de la date de début. */
export function dateEcheance(debut, frequence, n) {
  const [a, m, j] = debut.split('-').map(Number);
  if (frequence === 'hebdomadaire') {
    return new Date(Date.UTC(a, m - 1, j + 7 * n)).toISOString().slice(0, 10);
  }
  // Mensuelle : même jour chaque mois, ramené au dernier jour si le mois est plus court
  const cible = new Date(Date.UTC(a, m - 1 + n, 1));
  const dernierJour = new Date(Date.UTC(cible.getUTCFullYear(), cible.getUTCMonth() + 1, 0)).getUTCDate();
  cible.setUTCDate(Math.min(j, dernierJour));
  return cible.toISOString().slice(0, 10);
}

function melanger(tableau) {
  const t = [...tableau];
  for (let i = t.length - 1; i > 0; i--) {
    const k = randomInt(i + 1);
    [t[i], t[k]] = [t[k], t[i]];
  }
  return t;
}

// ---------- Accès aux données ----------

/** Charge la tontine si l'utilisateur en est membre (sinon 404, sans révéler son existence). */
async function chargerPourMembre(db, tontineId, utilisateurId) {
  const { rows } = await db.query(
    `SELECT t.*, m.id AS mon_membre_id
       FROM tontines t JOIN membres m ON m.tontine_id = t.id
      WHERE t.id = $1 AND m.utilisateur_id = $2`,
    [tontineId, utilisateurId],
  );
  if (!rows[0]) throw nonTrouve('Tontine introuvable');
  return rows[0];
}

function exigerAdmin(tontine, utilisateurId) {
  if (tontine.admin_id !== utilisateurId) throw interdit("Seul l'administrateur de la tontine peut faire cela");
}

async function tourCourant(db, tontineId) {
  const { rows } = await db.query(
    `SELECT * FROM tours WHERE tontine_id = $1 AND statut <> 'verse' ORDER BY numero LIMIT 1`,
    [tontineId],
  );
  return rows[0] ?? null;
}

async function nombreMembres(db, tontineId) {
  const { rows } = await db.query('SELECT COUNT(*) AS n FROM membres WHERE tontine_id = $1', [tontineId]);
  return Number(rows[0].n);
}

/** Passe le tour en « collecte complète » si tous les membres ont une cotisation confirmée. */
async function verifierCollecteComplete(db, tour) {
  const n = await nombreMembres(db, tour.tontine_id);
  const { rows } = await db.query(
    `SELECT COUNT(*) AS n FROM cotisations WHERE tour_id = $1 AND statut = 'confirmee'`,
    [tour.id],
  );
  if (Number(rows[0].n) >= n) {
    await db.query(`UPDATE tours SET statut = 'collecte_complete' WHERE id = $1 AND statut = 'en_collecte'`, [tour.id]);
  }
}

async function detailTontine(db, tontineId, utilisateurId) {
  const t = await chargerPourMembre(db, tontineId, utilisateurId);
  const membres = (
    await db.query(
      `SELECT m.id, m.rang, m.utilisateur_id, u.nom, u.telephone
         FROM membres m JOIN utilisateurs u ON u.id = m.utilisateur_id
        WHERE m.tontine_id = $1
        ORDER BY m.rang NULLS LAST, m.id`,
      [tontineId],
    )
  ).rows;
  const nomMembre = new Map(membres.map((m) => [m.id, m.nom]));

  const tours = (
    await db.query('SELECT * FROM tours WHERE tontine_id = $1 ORDER BY numero', [tontineId])
  ).rows.map((r) => ({
    id: r.id,
    numero: r.numero,
    beneficiaire: { membreId: r.beneficiaire_id, nom: nomMembre.get(r.beneficiaire_id) },
    dateEcheance: jour(r.date_echeance),
    statut: r.statut,
    referenceVersement: r.reference_versement,
    verseLe: r.verse_le,
  }));

  const courant = await tourCourant(db, tontineId);
  let tourEnCours = null;
  let maCotisation = null;
  if (courant) {
    const cotisations = (
      await db.query('SELECT * FROM cotisations WHERE tour_id = $1 ORDER BY id', [courant.id])
    ).rows;
    const parMembre = new Map(cotisations.map((c) => [c.membre_id, c]));
    const lignes = membres.map((m) => {
      const c = parMembre.get(m.id);
      return {
        cotisationId: c?.id ?? null,
        membreId: m.id,
        nom: m.nom,
        statut: c?.statut ?? 'non_payee',
        methode: c?.methode ?? null,
        reference: c?.reference ?? null,
      };
    });
    const confirmees = cotisations.filter((c) => c.statut === 'confirmee');
    tourEnCours = {
      ...tours.find((x) => x.id === courant.id),
      cotisations: lignes,
      nombrePayes: confirmees.length,
      totalCollecte: confirmees.reduce((s, c) => s + c.montant, 0),
    };
    maCotisation = lignes.find((l) => l.membreId === t.mon_membre_id) ?? null;
  }

  return {
    id: t.id,
    nom: t.nom,
    montant: t.montant,
    frequence: t.frequence,
    maxMembres: t.max_membres,
    codeInvitation: t.code_invitation,
    statut: t.statut,
    dateDebut: jour(t.date_debut),
    estAdmin: t.admin_id === utilisateurId,
    cagnotte: t.montant * membres.length,
    membres: membres.map((m) => ({
      id: m.id,
      nom: m.nom,
      telephone: m.telephone,
      rang: m.rang,
      estAdmin: m.utilisateur_id === t.admin_id,
      estMoi: m.utilisateur_id === utilisateurId,
    })),
    tours,
    tourEnCours,
    maCotisation,
  };
}

// ---------- Routes ----------

export function tontinesRouter({ pool, paiements }) {
  const router = Router();

  // Mes tontines
  router.get('/', async (req, res) => {
    const { rows } = await pool.query(
      `SELECT t.id, t.nom, t.montant, t.frequence, t.statut, t.max_membres, t.admin_id, COUNT(x.id) AS nb
         FROM tontines t
         JOIN membres m ON m.tontine_id = t.id AND m.utilisateur_id = $1
         JOIN membres x ON x.tontine_id = t.id
        GROUP BY t.id, t.nom, t.montant, t.frequence, t.statut, t.max_membres, t.admin_id
        ORDER BY t.id DESC`,
      [req.utilisateur.id],
    );
    const resultat = [];
    for (const r of rows) {
      const courant = await tourCourant(pool, r.id);
      let prochainTour = null;
      if (courant) {
        const b = await pool.query(
          'SELECT u.nom FROM membres m JOIN utilisateurs u ON u.id = m.utilisateur_id WHERE m.id = $1',
          [courant.beneficiaire_id],
        );
        prochainTour = { numero: courant.numero, dateEcheance: jour(courant.date_echeance), beneficiaire: b.rows[0]?.nom };
      }
      resultat.push({
        id: r.id,
        nom: r.nom,
        montant: r.montant,
        frequence: r.frequence,
        statut: r.statut,
        maxMembres: r.max_membres,
        nombreMembres: Number(r.nb),
        estAdmin: r.admin_id === req.utilisateur.id,
        prochainTour,
      });
    }
    res.json(resultat);
  });

  // Créer une tontine (le créateur en devient l'administrateur et le premier membre)
  router.post('/', async (req, res) => {
    const d = valider(schemaCreation, req.body);
    const id = await withTransaction(pool, async (db) => {
      let tontine;
      for (let essai = 0; essai < 5 && !tontine; essai++) {
        const code = genererCode();
        const pris = await db.query('SELECT 1 FROM tontines WHERE code_invitation = $1', [code]);
        if (pris.rows.length) continue;
        tontine = (
          await db.query(
            `INSERT INTO tontines (nom, montant, frequence, max_membres, code_invitation, admin_id)
             VALUES ($1, $2, $3, $4, $5, $6) RETURNING id`,
            [d.nom, d.montant, d.frequence, d.maxMembres, code, req.utilisateur.id],
          )
        ).rows[0];
      }
      if (!tontine) throw conflit('Impossible de générer un code, réessayez');
      await db.query('INSERT INTO membres (tontine_id, utilisateur_id) VALUES ($1, $2)', [tontine.id, req.utilisateur.id]);
      return tontine.id;
    });
    res.status(201).json(await detailTontine(pool, id, req.utilisateur.id));
  });

  // Rejoindre avec un code d'invitation
  router.post('/rejoindre', async (req, res) => {
    const { code } = valider(schemaRejoindre, req.body);
    const id = await withTransaction(pool, async (db) => {
      const { rows } = await db.query('SELECT * FROM tontines WHERE code_invitation = $1', [code.toUpperCase()]);
      const t = rows[0];
      if (!t) throw nonTrouve("Code d'invitation inconnu");
      const deja = await db.query('SELECT 1 FROM membres WHERE tontine_id = $1 AND utilisateur_id = $2', [
        t.id,
        req.utilisateur.id,
      ]);
      if (deja.rows.length) throw conflit('Vous êtes déjà membre de cette tontine');
      if (t.statut !== 'ouverte') throw conflit('Cette tontine a déjà démarré, les inscriptions sont fermées');
      if ((await nombreMembres(db, t.id)) >= t.max_membres) throw conflit('Cette tontine est complète');
      await db.query('INSERT INTO membres (tontine_id, utilisateur_id) VALUES ($1, $2)', [t.id, req.utilisateur.id]);
      return t.id;
    });
    res.status(201).json(await detailTontine(pool, id, req.utilisateur.id));
  });

  // Détail
  router.get('/:id', async (req, res) => {
    const id = valider(idParam, req.params.id);
    res.json(await detailTontine(pool, id, req.utilisateur.id));
  });

  // Quitter (avant le démarrage, sauf l'administrateur)
  router.delete('/:id/membres/moi', async (req, res) => {
    const id = valider(idParam, req.params.id);
    const t = await chargerPourMembre(pool, id, req.utilisateur.id);
    if (t.admin_id === req.utilisateur.id) throw conflit("L'administrateur ne peut pas quitter sa tontine");
    if (t.statut !== 'ouverte') throw conflit('Impossible de quitter une tontine déjà démarrée');
    await pool.query('DELETE FROM membres WHERE id = $1', [t.mon_membre_id]);
    res.status(204).end();
  });

  // Démarrer : fixe l'ordre de passage et crée le calendrier des tours
  router.post('/:id/demarrer', async (req, res) => {
    const id = valider(idParam, req.params.id);
    const d = valider(schemaDemarrage, req.body);
    const debut = d.dateDebut ?? aujourdhui();
    if (debut < aujourdhui()) throw invalide('dateDebut : la date de début ne peut pas être dans le passé');

    await withTransaction(pool, async (db) => {
      const t = await chargerPourMembre(db, id, req.utilisateur.id);
      exigerAdmin(t, req.utilisateur.id);
      if (t.statut !== 'ouverte') throw conflit('Cette tontine a déjà démarré');
      const membres = (await db.query('SELECT id FROM membres WHERE tontine_id = $1 ORDER BY id', [id])).rows;
      if (membres.length < 2) throw conflit('Il faut au moins 2 membres pour démarrer');

      // Verrou optimiste : seule une requête peut faire passer la tontine de « ouverte » à « en_cours »
      const maj = await db.query(
        `UPDATE tontines SET statut = 'en_cours', date_debut = $2 WHERE id = $1 AND statut = 'ouverte' RETURNING id`,
        [id, debut],
      );
      if (!maj.rows.length) throw conflit('Cette tontine a déjà démarré');
      const ordre = d.ordre === 'tirage' ? melanger(membres) : membres;
      for (let i = 0; i < ordre.length; i++) {
        await db.query('UPDATE membres SET rang = $1 WHERE id = $2', [i + 1, ordre[i].id]);
        await db.query(
          'INSERT INTO tours (tontine_id, numero, beneficiaire_id, date_echeance) VALUES ($1, $2, $3, $4)',
          [id, i + 1, ordre[i].id, dateEcheance(debut, t.frequence, i)],
        );
      }
    });
    res.json(await detailTontine(pool, id, req.utilisateur.id));
  });

  // Payer sa cotisation pour le tour en cours
  router.post('/:id/cotisations', async (req, res) => {
    const id = valider(idParam, req.params.id);
    const { methode } = valider(schemaCotisation, req.body);
    const t = await chargerPourMembre(pool, id, req.utilisateur.id);
    if (t.statut !== 'en_cours') throw conflit("Cette tontine n'est pas en cours");
    const tour = await tourCourant(pool, id);
    if (!tour || tour.statut !== 'en_collecte') throw conflit('La collecte de ce tour est déjà complète');

    // Réserve la cotisation (la contrainte UNIQUE empêche les doubles paiements simultanés)
    const existante = (
      await pool.query('SELECT * FROM cotisations WHERE tour_id = $1 AND membre_id = $2', [tour.id, t.mon_membre_id])
    ).rows[0];
    let cotisationId;
    if (existante) {
      if (existante.statut === 'confirmee') throw conflit('Vous avez déjà payé ce tour');
      if (existante.statut === 'en_attente') throw conflit('Un paiement est déjà en attente de confirmation');
      const r = await pool.query(
        `UPDATE cotisations SET methode = $2, statut = 'en_attente', reference = NULL, cree_le = NOW()
          WHERE id = $1 AND statut = 'echouee' RETURNING id`,
        [existante.id, methode],
      );
      if (!r.rows.length) throw conflit('Un paiement est déjà en cours');
      cotisationId = existante.id;
    } else {
      cotisationId = (
        await pool.query(
          `INSERT INTO cotisations (tour_id, membre_id, montant, methode) VALUES ($1, $2, $3, $4) RETURNING id`,
          [tour.id, t.mon_membre_id, t.montant, methode],
        )
      ).rows[0].id;
    }

    // Espèces : l'administrateur confirme à la réception. Mobile money : on appelle le fournisseur.
    if (methode !== 'especes') {
      let resultat;
      try {
        resultat = await paiements.collecter({
          telephone: req.utilisateur.telephone,
          montant: t.montant,
          methode,
          description: `Tontine ${t.nom} – tour ${tour.numero}`,
        });
      } catch (err) {
        await pool.query(`UPDATE cotisations SET statut = 'echouee' WHERE id = $1`, [cotisationId]);
        throw err;
      }
      await pool.query(
        `UPDATE cotisations SET statut = $2, reference = $3,
                confirmee_le = CASE WHEN $2 = 'confirmee' THEN NOW() ELSE NULL END
          WHERE id = $1`,
        [cotisationId, resultat.statut, resultat.reference],
      );
      if (resultat.statut === 'confirmee') await verifierCollecteComplete(pool, tour);
    }
    res.status(201).json(await detailTontine(pool, id, req.utilisateur.id));
  });

  // Admin : confirmer ou refuser une cotisation en espèces
  for (const [action, statut] of [
    ['confirmer', 'confirmee'],
    ['refuser', 'echouee'],
  ]) {
    router.post(`/:id/cotisations/:cid/${action}`, async (req, res) => {
      const id = valider(idParam, req.params.id);
      const cid = valider(idParam, req.params.cid);
      const t = await chargerPourMembre(pool, id, req.utilisateur.id);
      exigerAdmin(t, req.utilisateur.id);
      const { rows } = await pool.query(
        `SELECT c.*, tr.tontine_id FROM cotisations c JOIN tours tr ON tr.id = c.tour_id WHERE c.id = $1`,
        [cid],
      );
      const c = rows[0];
      if (!c || c.tontine_id !== id) throw nonTrouve('Cotisation introuvable');
      if (c.methode !== 'especes') throw conflit('Seules les cotisations en espèces se confirment à la main');
      const maj = await pool.query(
        `UPDATE cotisations SET statut = $2, confirmee_le = CASE WHEN $2 = 'confirmee' THEN NOW() ELSE NULL END
          WHERE id = $1 AND statut = 'en_attente' RETURNING id`,
        [cid, statut],
      );
      if (!maj.rows.length) throw conflit("Cette cotisation n'est plus en attente");
      if (statut === 'confirmee') {
        const tour = (await pool.query('SELECT * FROM tours WHERE id = $1', [c.tour_id])).rows[0];
        await verifierCollecteComplete(pool, tour);
      }
      res.json(await detailTontine(pool, id, req.utilisateur.id));
    });
  }

  // Admin : verser la cagnotte au bénéficiaire du tour
  router.post('/:id/tours/:tid/verser', async (req, res) => {
    const id = valider(idParam, req.params.id);
    const tid = valider(idParam, req.params.tid);
    const { methode } = valider(schemaVersement, req.body);
    const t = await chargerPourMembre(pool, id, req.utilisateur.id);
    exigerAdmin(t, req.utilisateur.id);
    const tour = (await pool.query('SELECT * FROM tours WHERE id = $1 AND tontine_id = $2', [tid, id])).rows[0];
    if (!tour) throw nonTrouve('Tour introuvable');
    if (tour.statut === 'verse') throw conflit('Ce tour a déjà été versé');
    if (tour.statut !== 'collecte_complete') throw conflit("Toutes les cotisations de ce tour ne sont pas encore payées");

    // Bloque le tour pendant le versement pour éviter un double versement
    const verrou = await pool.query(
      `UPDATE tours SET statut = 'verse' WHERE id = $1 AND statut = 'collecte_complete' RETURNING id`,
      [tid],
    );
    if (!verrou.rows.length) throw conflit('Ce tour a déjà été versé');

    const beneficiaire = (
      await pool.query(
        'SELECT u.telephone FROM membres m JOIN utilisateurs u ON u.id = m.utilisateur_id WHERE m.id = $1',
        [tour.beneficiaire_id],
      )
    ).rows[0];
    const n = await nombreMembres(pool, id);
    let resultat;
    try {
      resultat = await paiements.verser({
        telephone: beneficiaire.telephone,
        montant: t.montant * n,
        methode,
        description: `Tontine ${t.nom} – cagnotte du tour ${tour.numero}`,
      });
    } catch (err) {
      resultat = { statut: 'echouee' };
    }
    if (resultat.statut !== 'confirmee') {
      await pool.query(`UPDATE tours SET statut = 'collecte_complete' WHERE id = $1`, [tid]);
      throw conflit('Le versement a échoué, réessayez');
    }
    await pool.query('UPDATE tours SET reference_versement = $2, verse_le = NOW() WHERE id = $1', [
      tid,
      resultat.reference,
    ]);
    if (!(await tourCourant(pool, id))) {
      await pool.query(`UPDATE tontines SET statut = 'terminee' WHERE id = $1`, [id]);
    }
    res.json(await detailTontine(pool, id, req.utilisateur.id));
  });

  return router;
}

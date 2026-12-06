import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import request from 'supertest';
import { newDb } from 'pg-mem';
import { createApp } from '../src/app.js';
import { createPool, migrate } from '../src/db.js';
import { SimulateurPaiement } from '../src/paiements.js';
import { normaliserTelephone } from '../src/auth.js';
import { dateEcheance } from '../src/tontines.js';

let app;
let pool;
after(() => pool?.end?.());
const TEL_ECHEC = '+221760000009';

before(async () => {
  // Par défaut : base PostgreSQL en mémoire (pg-mem).
  // Avec TEST_DATABASE_URL=postgres://… : vraie base PostgreSQL (elle est vidée !).

  if (process.env.TEST_DATABASE_URL) {
    pool = createPool(process.env.TEST_DATABASE_URL);
    await pool.query('DROP TABLE IF EXISTS cotisations, tours, membres, tontines, utilisateurs CASCADE');

  } else {
    const { Pool } = newDb().adapters.createPg();
    pool = new Pool();
  }
  await migrate(pool);
  app = createApp({
    pool,
    jwtSecret: 'secret-de-test-suffisamment-long-pour-jwt',
    paiements: new SimulateurPaiement({ echecPourTelephones: [TEL_ECHEC] }),
    limiteRequetes: false,
  });
});

async function inscrire(telephone, nom, pin = '2580') {
  const r = await request(app).post('/api/auth/inscription').send({ telephone, nom, pin });
  assert.equal(r.status, 201, JSON.stringify(r.body));
  return r.body.token;
}
const api = (token) => ({
  get: (u) => request(app).get(u).set('Authorization', `Bearer ${token}`),
  post: (u, b = {}) => request(app).post(u).set('Authorization', `Bearer ${token}`).send(b),
  del: (u) => request(app).delete(u).set('Authorization', `Bearer ${token}`),
});

test('normalisation des numéros sénégalais', () => {
  assert.equal(normaliserTelephone('77 123 45 67'), '+221771234567');
  assert.equal(normaliserTelephone('+221 70-123-45-67'), '+221701234567');
  assert.equal(normaliserTelephone('00221781234567'), '+221781234567');
  assert.equal(normaliserTelephone('33 123 45 67'), null); // fixe
  assert.equal(normaliserTelephone('7712345'), null);
});

test('calendrier des échéances', () => {
  assert.equal(dateEcheance('2027-01-31', 'mensuelle', 1), '2027-02-28');
  assert.equal(dateEcheance('2027-01-31', 'mensuelle', 2), '2027-03-31');
  assert.equal(dateEcheance('2027-12-15', 'mensuelle', 1), '2028-01-15');
  assert.equal(dateEcheance('2027-12-29', 'hebdomadaire', 1), '2028-01-05');
});

test('authentification', async () => {
  const token = await inscrire('77 000 00 01', 'Awa Diop');
  const moi = await api(token).get('/api/moi');
  assert.equal(moi.body.telephone, '+221770000001');

  assert.equal((await request(app).post('/api/auth/inscription').send({ telephone: '770000001', nom: 'X', pin: '9999' })).status, 400);
  assert.equal((await request(app).post('/api/auth/inscription').send({ telephone: '770000001', nom: 'Awa', pin: '9876' })).status, 409);
  assert.equal((await request(app).post('/api/auth/inscription').send({ telephone: '770000002', nom: 'Awa', pin: '1234' })).status, 400);
  assert.equal((await request(app).post('/api/auth/connexion').send({ telephone: '770000001', pin: '2580' })).status, 200);
  assert.equal((await request(app).get('/api/moi')).status, 401);
  assert.equal((await request(app).get('/api/moi').set('Authorization', 'Bearer faux')).status, 401);

  // Blocage après 5 échecs
  await inscrire('770000003', 'Moussa Fall');
  for (let i = 0; i < 5; i++) {
    const r = await request(app).post('/api/auth/connexion').send({ telephone: '770000003', pin: '0001' });
    assert.equal(r.status, 401);
  }
  const bloque = await request(app).post('/api/auth/connexion').send({ telephone: '770000003', pin: '2580' });
  assert.equal(bloque.status, 429);
});

test("cycle complet d'une tontine à 3 membres", async () => {
  const admin = api(await inscrire('771111111', 'Fatou Ndiaye'));
  const b = api(await inscrire('781111111', 'Ibrahima Sarr'));
  const c = api(await inscrire('761111111', 'Khady Ba'));
  const intrus = api(await inscrire('751111111', 'Intrus'));

  let r = await admin.post('/api/tontines', { nom: 'Tontine du quartier', montant: 10000, frequence: 'mensuelle', maxMembres: 3 });
  assert.equal(r.status, 201, JSON.stringify(r.body));
  const id = r.body.id;
  const code = r.body.codeInvitation;
  assert.match(code, /^[A-Z2-9]{6}$/);
  assert.equal(r.body.estAdmin, true);

  // Démarrage impossible à 1 membre
  assert.equal((await admin.post(`/api/tontines/${id}/demarrer`)).status, 409);

  assert.equal((await b.post('/api/tontines/rejoindre', { code: code.toLowerCase() })).status, 201);
  assert.equal((await b.post('/api/tontines/rejoindre', { code })).status, 409); // déjà membre
  assert.equal((await c.post('/api/tontines/rejoindre', { code })).status, 201);
  assert.equal((await intrus.post('/api/tontines/rejoindre', { code })).status, 409); // complète

  // Un non-membre ne voit pas la tontine ; un membre ne peut pas démarrer
  assert.equal((await intrus.get(`/api/tontines/${id}`)).status, 404);
  assert.equal((await b.post(`/api/tontines/${id}/demarrer`)).status, 403);
  assert.equal((await admin.post(`/api/tontines/${id}/demarrer`, { dateDebut: '2020-01-01' })).status, 400);

  r = await admin.post(`/api/tontines/${id}/demarrer`, { ordre: 'inscription', dateDebut: '2099-01-31' });
  assert.equal(r.status, 200, JSON.stringify(r.body));
  assert.equal(r.body.statut, 'en_cours');
  assert.equal(r.body.tours.length, 3);
  assert.deepEqual(r.body.tours.map((t) => t.dateEcheance), ['2099-01-31', '2099-02-28', '2099-03-31']);
  assert.equal(r.body.tours[0].beneficiaire.nom, 'Fatou Ndiaye');
  assert.equal(r.body.cagnotte, 30000);
  assert.equal((await admin.post(`/api/tontines/${id}/demarrer`)).status, 409);
  assert.equal((await intrus.post('/api/tontines/rejoindre', { code })).status, 409);

  for (let numero = 1; numero <= 3; numero++) {
    // Versement refusé tant que la collecte n'est pas complète
    let d = (await admin.get(`/api/tontines/${id}`)).body;
    const tourId = d.tourEnCours.id;
    assert.equal(d.tourEnCours.numero, numero);
    assert.equal((await admin.post(`/api/tontines/${id}/tours/${tourId}/verser`)).status, 409);

    assert.equal((await admin.post(`/api/tontines/${id}/cotisations`, { methode: 'wave' })).status, 201);
    assert.equal((await admin.post(`/api/tontines/${id}/cotisations`, { methode: 'wave' })).status, 409); // double paiement
    assert.equal((await b.post(`/api/tontines/${id}/cotisations`, { methode: 'orange_money' })).status, 201);

    // C paie en espèces : en attente jusqu'à confirmation de l'admin
    r = await c.post(`/api/tontines/${id}/cotisations`, { methode: 'especes' });
    assert.equal(r.status, 201);
    assert.equal(r.body.maCotisation.statut, 'en_attente');
    const cid = r.body.maCotisation.cotisationId;
    assert.equal((await c.post(`/api/tontines/${id}/cotisations/${cid}/confirmer`)).status, 403);
    if (numero === 1) {
      // Refus puis nouveau paiement
      assert.equal((await admin.post(`/api/tontines/${id}/cotisations/${cid}/refuser`)).status, 200);
      assert.equal((await c.post(`/api/tontines/${id}/cotisations`, { methode: 'especes' })).status, 201);
    }
    r = await admin.post(`/api/tontines/${id}/cotisations/${cid}/confirmer`);
    assert.equal(r.status, 200, JSON.stringify(r.body));
    assert.equal(r.body.tourEnCours.statut, 'collecte_complete');
    assert.equal(r.body.tourEnCours.totalCollecte, 30000);

    assert.equal((await b.post(`/api/tontines/${id}/tours/${tourId}/verser`)).status, 403);
    r = await admin.post(`/api/tontines/${id}/tours/${tourId}/verser`, { methode: 'wave' });
    assert.equal(r.status, 200, JSON.stringify(r.body));
    assert.equal(r.body.tours[numero - 1].statut, 'verse');
    assert.match(r.body.tours[numero - 1].referenceVersement, /^VERS-WAVE-SIM-/);
    assert.equal((await admin.post(`/api/tontines/${id}/tours/${tourId}/verser`)).status, 409);
  }

  r = await b.get(`/api/tontines/${id}`);
  assert.equal(r.body.statut, 'terminee');
  assert.equal(r.body.tourEnCours, null);
  assert.equal((await b.post(`/api/tontines/${id}/cotisations`, { methode: 'wave' })).status, 409);

  const liste = await c.get('/api/tontines');
  assert.equal(liste.status, 200, JSON.stringify(liste.body));
  assert.equal(liste.body.length, 1);
  assert.equal(liste.body[0].nombreMembres, 3);
  assert.equal(liste.body[0].statut, 'terminee');
});

test('liste des tontines', async () => {
  const u = api(await inscrire('774444444', 'Liste Test'));
  await u.post('/api/tontines', { nom: 'Première', montant: 1000, frequence: 'hebdomadaire', maxMembres: 4 });
  const liste = (await u.get('/api/tontines')).body;
  assert.equal(liste.length, 1);
  assert.equal(liste[0].nombreMembres, 1);
});

test('paiement mobile échoué puis réessayé, départ et tirage au sort', async () => {
  const admin = api(await inscrire('772222222', 'Admin Deux'));
  const malchanceux = api(await inscrire(TEL_ECHEC, 'Paiement Refusé'));
  const partant = api(await inscrire('702222222', 'Va Partir'));
  const t = (await admin.post('/api/tontines', { nom: 'Hebdo', montant: 2000, frequence: 'hebdomadaire', maxMembres: 5 })).body;
  await malchanceux.post('/api/tontines/rejoindre', { code: t.codeInvitation });
  await partant.post('/api/tontines/rejoindre', { code: t.codeInvitation });

  assert.equal((await admin.del(`/api/tontines/${t.id}/membres/moi`)).status, 409);
  assert.equal((await partant.del(`/api/tontines/${t.id}/membres/moi`)).status, 204);
  assert.equal((await partant.get(`/api/tontines/${t.id}`)).status, 404);

  const r = await admin.post(`/api/tontines/${t.id}/demarrer`, { ordre: 'tirage' });
  assert.equal(r.status, 200);
  assert.deepEqual(r.body.membres.map((m) => m.rang).sort(), [1, 2]);

  let p = await malchanceux.post(`/api/tontines/${t.id}/cotisations`, { methode: 'wave' });
  assert.equal(p.body.maCotisation.statut, 'echouee');
  p = await malchanceux.post(`/api/tontines/${t.id}/cotisations`, { methode: 'especes' });
  assert.equal(p.body.maCotisation.statut, 'en_attente');
});

test('validation des entrées', async () => {
  const u = api(await inscrire('773333333', 'Valid Ation'));
  assert.equal((await u.post('/api/tontines', { nom: 'A', montant: 100, frequence: 'mensuelle', maxMembres: 3 })).status, 400);
  assert.equal((await u.post('/api/tontines', { nom: 'Bon nom', montant: 5000, frequence: 'annuelle', maxMembres: 3 })).status, 400);
  assert.equal((await u.post('/api/tontines', { nom: 'Bon nom', montant: 5000.5, frequence: 'mensuelle', maxMembres: 3 })).status, 400);
  assert.equal((await u.get('/api/tontines/abc')).status, 400);
  assert.equal((await u.post('/api/tontines/rejoindre', { code: 'ZZZZZZ' })).status, 404);
  const r = await request(app).post('/api/auth/connexion').set('Content-Type', 'application/json').send('{mauvais json');
  assert.equal(r.status, 400);
});

test('requêtes simultanées : pas de double paiement ni de double versement', async () => {
  const a = api(await inscrire('775555555', 'Simul Tané'));
  const b = api(await inscrire('785555555', 'Autre Membre'));
  const t = (await a.post('/api/tontines', { nom: 'Course', montant: 1000, frequence: 'hebdomadaire', maxMembres: 2 })).body;
  await b.post('/api/tontines/rejoindre', { code: t.codeInvitation });
  const demarrages = await Promise.all([1, 2, 3].map(() => a.post(`/api/tontines/${t.id}/demarrer`, { ordre: 'inscription' })));
  assert.deepEqual(demarrages.map((r) => r.status).sort(), [200, 409, 409]);

  const paiements = await Promise.all([1, 2, 3].map(() => a.post(`/api/tontines/${t.id}/cotisations`, { methode: 'wave' })));
  assert.equal(paiements.filter((r) => r.status === 201).length, 1);
  await b.post(`/api/tontines/${t.id}/cotisations`, { methode: 'wave' });
  const d = (await a.get(`/api/tontines/${t.id}`)).body;
  assert.equal(d.tourEnCours.statut, 'collecte_complete');
  assert.equal(d.tours.length, 2);
  const versements = await Promise.all([1, 2, 3].map(() => a.post(`/api/tontines/${t.id}/tours/${d.tourEnCours.id}/verser`)));
  assert.equal(versements.filter((r) => r.status === 200).length, 1);
});

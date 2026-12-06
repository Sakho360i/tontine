import { createApp } from './app.js';
import { createPool, migrate } from './db.js';
import { SimulateurPaiement } from './paiements.js';

const { DATABASE_URL, JWT_SECRET, PORT = 3000 } = process.env;

if (!DATABASE_URL) throw new Error('Variable DATABASE_URL manquante');
if (!JWT_SECRET || JWT_SECRET.length < 32) throw new Error('JWT_SECRET manquant ou trop court (32 caractères minimum)');

const pool = createPool(DATABASE_URL);
await migrate(pool);

// Remplacez le simulateur par les vrais fournisseurs (Wave, Orange Money) quand vous aurez les clés marchand.
const paiements = new SimulateurPaiement();

createApp({ pool, jwtSecret: JWT_SECRET, paiements }).listen(PORT, () => {
  console.log(`API Tontine Solidaire démarrée sur le port ${PORT}`);
});

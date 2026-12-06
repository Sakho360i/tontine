# Tontine Solidaire

Application d'épargne collective (tontine) pour le Sénégal : un groupe de personnes cotise le même montant chaque semaine ou chaque mois, et à chaque tour, un membre reçoit toute la cagnotte.

```
tontine/
├── server/      API Node.js + PostgreSQL (prête pour Render)
├── android/     Application Android native (Kotlin + Jetpack Compose)
└── render.yaml  Déploiement Render en un clic (API + base de données)
```

## Fonctionnalités

| Pour tous les membres | Pour l'administrateur (créateur) |
|---|---|
| Compte avec numéro sénégalais + code PIN | Créer une tontine (montant, fréquence, nombre de membres) |
| Rejoindre une tontine avec un code d'invitation | Partager le code d'invitation (WhatsApp, SMS…) |
| Voir le calendrier des tours et l'ordre de passage | Démarrer : ordre par tirage au sort ou par inscription |
| Payer sa cotisation : Wave, Orange Money ou espèces | Confirmer ou refuser les paiements en espèces |
| Suivre qui a payé et le montant collecté | Verser la cagnotte au bénéficiaire du tour |
| Quitter une tontine avant son démarrage | |

**Règles appliquées par le serveur :** pas de double paiement ni de double versement (même avec des clics simultanés), versement seulement quand tout le monde a payé, la tontine se termine automatiquement après le dernier tour, un non-membre ne peut pas voir une tontine, blocage du compte 15 minutes après 5 codes PIN faux.

## Paiements mobile money

Les paiements Wave et Orange Money passent par un **simulateur** (`server/src/paiements.js`) qui confirme tout immédiatement, avec des références du type `WAVE-SIM-…`. Quand vous aurez vos clés marchand :

1. Créez une classe `WaveProvider` (et/ou `OrangeMoneyProvider`) avec les deux méthodes `collecter()` et `verser()` décrites dans `paiements.js`.
2. Remplacez `new SimulateurPaiement()` par votre classe dans `server/src/index.js`.
3. Pour Wave, le paiement est confirmé par un webhook : renvoyez `statut: 'en_attente'` dans `collecter()` et ajoutez une route webhook qui passe la cotisation en `confirmee`.

## Lancer le serveur sur votre PC (Windows / PowerShell)

Prérequis : Node.js 20 ou plus et PostgreSQL.

```powershell
cd server
npm install
copy .env.example .env      # puis modifiez DATABASE_URL et JWT_SECRET dans .env
npm run dev                 # API sur http://localhost:3000
npm test                    # 8 tests automatiques (pas besoin de PostgreSQL)
```

Les tables sont créées automatiquement au démarrage.

## Déployer sur Render

1. Poussez le dossier `tontine` sur un nouveau dépôt GitHub.
2. Sur Render : **New → Blueprint**, choisissez le dépôt. Render lit `render.yaml` et crée l'API et la base PostgreSQL, et génère `JWT_SECRET`.
3. Notez l'adresse du service (ex. `https://tontine-solidaire-api.onrender.com`) et vérifiez `…/health`.

> L'offre gratuite de Render met le service en veille : la première requête peut prendre ~30 secondes. La base gratuite de Render expire après 30 jours : passez à une offre payante avant de mettre de vrais utilisateurs.

## Application Android

1. Ouvrez le dossier `android` dans **Android Studio** (Ladybug ou plus récent) et laissez Gradle se synchroniser.
2. **Test sur émulateur** : lancez le serveur sur votre PC (`npm run dev`), puis lancez l'app en mode debug. Elle appelle `http://10.0.2.2:3000/`, qui désigne votre PC vu depuis l'émulateur.
3. **Test sur un vrai téléphone** ou version finale : dans `android/app/build.gradle.kts`, mettez l'adresse Render dans `API_URL` (ligne `release`), puis **Build → Generate Signed App Bundle / APK**.

Structure du code Android :

```
app/src/main/java/sn/tontine/solidaire/
├── MainActivity.kt          navigation entre les écrans
├── data/                    modèles, appels API (Retrofit), session (DataStore)
└── ui/
    ├── TontineViewModel.kt  état de l'app et appels au serveur
    ├── Format.kt            FCFA, dates, libellés en français
    └── ecrans/              Connexion, Accueil, Création, Détail
```

## API (résumé)

Toutes les routes `/api/tontines…` demandent l'en-tête `Authorization: Bearer <jeton>`.

| Méthode | Route | Rôle |
|---|---|---|
| POST | `/api/auth/inscription` | `{telephone, nom, pin}` → jeton |
| POST | `/api/auth/connexion` | `{telephone, pin}` → jeton |
| GET | `/api/tontines` | Mes tontines |
| POST | `/api/tontines` | Créer `{nom, montant, frequence, maxMembres}` |
| POST | `/api/tontines/rejoindre` | `{code}` |
| GET | `/api/tontines/:id` | Détail complet (membres, tours, cotisations) |
| DELETE | `/api/tontines/:id/membres/moi` | Quitter (avant démarrage) |
| POST | `/api/tontines/:id/demarrer` | Admin : `{ordre: "tirage"\|"inscription", dateDebut?}` |
| POST | `/api/tontines/:id/cotisations` | Payer : `{methode: "wave"\|"orange_money"\|"especes"}` |
| POST | `/api/tontines/:id/cotisations/:cid/confirmer` | Admin : espèces reçues |
| POST | `/api/tontines/:id/cotisations/:cid/refuser` | Admin : refuser |
| POST | `/api/tontines/:id/tours/:tid/verser` | Admin : verser la cagnotte `{methode}` |

Les erreurs renvoient `{ "erreur": "message en français", "code": "..." }`.

## Avant la mise en production

- Brancher les vraies API Wave / Orange Money (voir plus haut).
- Ajouter la vérification du numéro par SMS (code OTP) à l'inscription.
- Renseignez-vous auprès de la BCEAO : collecter et reverser de l'argent pour le compte de tiers peut exiger un agrément ou un partenariat avec un établissement agréé.
- Ajouter des rappels (SMS ou notifications) avant chaque échéance.

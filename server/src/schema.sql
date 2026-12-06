-- Schéma de la base Tontine Solidaire (PostgreSQL)
-- Les montants sont en FCFA (entiers, pas de centimes).

CREATE TABLE IF NOT EXISTS utilisateurs (
  id              SERIAL PRIMARY KEY,
  telephone       TEXT NOT NULL UNIQUE,
  nom             TEXT NOT NULL,
  pin_hash        TEXT NOT NULL,
  echecs_connexion INTEGER NOT NULL DEFAULT 0,
  bloque_jusqua   TIMESTAMPTZ,
  cree_le         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS tontines (
  id              SERIAL PRIMARY KEY,
  nom             TEXT NOT NULL,
  montant         INTEGER NOT NULL CHECK (montant > 0),
  frequence       TEXT NOT NULL CHECK (frequence IN ('hebdomadaire', 'mensuelle')),
  max_membres     INTEGER NOT NULL CHECK (max_membres BETWEEN 2 AND 50),
  code_invitation TEXT NOT NULL UNIQUE,
  statut          TEXT NOT NULL DEFAULT 'ouverte' CHECK (statut IN ('ouverte', 'en_cours', 'terminee')),
  admin_id        INTEGER NOT NULL REFERENCES utilisateurs(id),
  date_debut      DATE,
  cree_le         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS membres (
  id          SERIAL PRIMARY KEY,
  tontine_id  INTEGER NOT NULL REFERENCES tontines(id),
  utilisateur_id INTEGER NOT NULL REFERENCES utilisateurs(id),
  rang        INTEGER,
  rejoint_le  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (tontine_id, utilisateur_id)
);

CREATE TABLE IF NOT EXISTS tours (
  id              SERIAL PRIMARY KEY,
  tontine_id      INTEGER NOT NULL REFERENCES tontines(id),
  numero          INTEGER NOT NULL,
  beneficiaire_id INTEGER NOT NULL REFERENCES membres(id),
  date_echeance   DATE NOT NULL,
  statut          TEXT NOT NULL DEFAULT 'en_collecte' CHECK (statut IN ('en_collecte', 'collecte_complete', 'verse')),
  reference_versement TEXT,
  verse_le        TIMESTAMPTZ,
  UNIQUE (tontine_id, numero)
);

CREATE TABLE IF NOT EXISTS cotisations (
  id          SERIAL PRIMARY KEY,
  tour_id     INTEGER NOT NULL REFERENCES tours(id),
  membre_id   INTEGER NOT NULL REFERENCES membres(id),
  montant     INTEGER NOT NULL CHECK (montant > 0),
  methode     TEXT NOT NULL CHECK (methode IN ('wave', 'orange_money', 'especes')),
  statut      TEXT NOT NULL DEFAULT 'en_attente' CHECK (statut IN ('en_attente', 'confirmee', 'echouee')),
  reference   TEXT,
  cree_le     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  confirmee_le TIMESTAMPTZ,
  UNIQUE (tour_id, membre_id)
);

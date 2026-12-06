import { randomBytes } from 'node:crypto';

/**
 * Interface d'un fournisseur de paiement mobile (Wave, Orange Money…).
 *
 *   collecter({ telephone, montant, description }) -> { statut: 'confirmee' | 'en_attente' | 'echouee', reference }
 *   verser({ telephone, montant, description })    -> { statut: 'confirmee' | 'echouee', reference }
 *
 * Le simulateur ci-dessous confirme tout immédiatement. Pour passer en production,
 * écrivez une classe WaveProvider / OrangeMoneyProvider avec la même interface
 * (appels à l'API marchand + webhook de confirmation) et branchez-la dans index.js.
 */
export class SimulateurPaiement {
  constructor({ echecPourTelephones = [] } = {}) {
    this.echecPourTelephones = new Set(echecPourTelephones);
  }

  #reference(prefixe) {
    return `${prefixe}-SIM-${randomBytes(6).toString('hex').toUpperCase()}`;
  }

  async collecter({ telephone, methode }) {
    const prefixe = methode === 'wave' ? 'WAVE' : 'OM';
    if (this.echecPourTelephones.has(telephone)) {
      return { statut: 'echouee', reference: this.#reference(prefixe) };
    }
    return { statut: 'confirmee', reference: this.#reference(prefixe) };
  }

  async verser({ methode }) {
    const prefixe = methode === 'wave' ? 'WAVE' : methode === 'orange_money' ? 'OM' : 'CASH';
    return { statut: 'confirmee', reference: this.#reference(`VERS-${prefixe}`) };
  }
}

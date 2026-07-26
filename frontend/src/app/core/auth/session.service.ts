import { Injectable, signal, computed } from '@angular/core';

export type Role = 'CLAIMANT' | 'STAFF';

export interface Session {
  userId: string;
  role: Role;
}

/**
 * Who is using the application.
 *
 * This is a stand-in, and deliberately a thin one. Real sign-in was out of scope for a
 * time-boxed build (ADR-006); what matters is that every other part of the app asks *this*
 * service who the user is, so replacing it with an OIDC session is a change to one file rather
 * than to every component and every HTTP call.
 */
@Injectable({ providedIn: 'root' })
export class SessionService {
  private static readonly STORAGE_KEY = 'chubb.claims.session';

  private readonly current = signal<Session>(SessionService.restore());

  readonly session = this.current.asReadonly();
  readonly userId = computed(() => this.current().userId);
  readonly role = computed(() => this.current().role);
  readonly isStaff = computed(() => this.current().role === 'STAFF');

  signInAs(userId: string, role: Role): void {
    const session: Session = { userId, role };
    this.current.set(session);
    localStorage.setItem(SessionService.STORAGE_KEY, JSON.stringify(session));
  }

  private static restore(): Session {
    const stored = localStorage.getItem(SessionService.STORAGE_KEY);
    if (!stored) {
      return { userId: 'claimant-anita', role: 'CLAIMANT' };
    }
    try {
      return JSON.parse(stored) as Session;
    } catch {
      // A corrupted entry should log the user in as a claimant, not crash the shell.
      return { userId: 'claimant-anita', role: 'CLAIMANT' };
    }
  }
}

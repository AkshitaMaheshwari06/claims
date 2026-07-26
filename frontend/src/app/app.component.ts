import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Role, SessionService } from './core/auth/session.service';

/**
 * Application shell: navigation for whichever audience is signed in, plus the role switcher
 * that stands in for real sign-in during the walkthrough.
 */
@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <nav class="top">
      <div class="inner">
        <strong>Chubb Claims</strong>
        @if (session.isStaff()) {
          <a routerLink="/queue" routerLinkActive="active">Work queue</a>
          <a routerLink="/dashboard" routerLinkActive="active">Dashboard</a>
        } @else {
          <a routerLink="/my-claims" routerLinkActive="active">My claims</a>
          <a routerLink="/lodge" routerLinkActive="active">Report an incident</a>
        }
        <span class="spacer"></span>
        <!-- Stands in for sign-in; see ADR-006. -->
        <select
          aria-label="Signed in as"
          [value]="session.role()"
          (change)="switchRole($any($event.target).value)"
        >
          <option value="CLAIMANT">Anita (claimant)</option>
          <option value="STAFF">Dan (claims officer)</option>
        </select>
      </div>
    </nav>
    <main class="layout">
      <router-outlet />
    </main>
  `,
})
export class AppComponent {
  readonly session = inject(SessionService);

  switchRole(role: Role): void {
    this.session.signInAs(role === 'STAFF' ? 'officer-dan' : 'claimant-anita', role);
    // Full reload so guards and resolvers re-run against the new identity, which is closer to
    // what a real sign-out/sign-in does than patching state in place.
    location.href = role === 'STAFF' ? '/queue' : '/my-claims';
  }
}

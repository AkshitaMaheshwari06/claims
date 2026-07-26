import { Routes } from '@angular/router';
import { roleGuard } from './core/auth/role.guard';

/**
 * One Angular application, two audiences.
 *
 * Claimant and staff areas are separate lazy-loaded route trees behind a role guard rather
 * than two builds or one screen full of `*ngIf="isStaff"`. That means a claimant never
 * downloads the assessment screens at all, and adding a third audience — a broker portal,
 * say — is a new route tree rather than another condition in every template. See ADR-007.
 */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'my-claims' },

  {
    path: 'my-claims',
    canActivate: [roleGuard('CLAIMANT')],
    loadComponent: () =>
      import('./features/claimant/my-claims.component').then((m) => m.MyClaimsComponent),
  },
  {
    path: 'lodge',
    canActivate: [roleGuard('CLAIMANT')],
    loadComponent: () =>
      import('./features/claimant/lodge-claim.component').then((m) => m.LodgeClaimComponent),
  },
  {
    path: 'my-claims/:claimId',
    canActivate: [roleGuard('CLAIMANT')],
    loadComponent: () =>
      import('./features/claimant/track-claim.component').then((m) => m.TrackClaimComponent),
  },

  {
    path: 'queue',
    canActivate: [roleGuard('STAFF')],
    loadComponent: () =>
      import('./features/staff/work-queue.component').then((m) => m.WorkQueueComponent),
  },
  {
    path: 'assess/:claimId',
    canActivate: [roleGuard('STAFF')],
    loadComponent: () =>
      import('./features/staff/assess-claim.component').then((m) => m.AssessClaimComponent),
  },
  {
    path: 'dashboard',
    canActivate: [roleGuard('STAFF')],
    loadComponent: () =>
      import('./features/staff/dashboard.component').then((m) => m.DashboardComponent),
  },

  { path: '**', redirectTo: '' },
];

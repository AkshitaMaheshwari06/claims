import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Role, SessionService } from './session.service';

/**
 * Keeps the two audiences out of each other's screens.
 *
 * This is a usability guard, not a security control: the server checks ownership on every
 * claimant read and write regardless of what the client believes. Stating that plainly matters
 * more than the guard itself, because a route guard that is mistaken for authorisation is how
 * a client-side check ends up being the only check.
 */
export function roleGuard(required: Role): CanActivateFn {
  return () => {
    const session = inject(SessionService);
    const router = inject(Router);

    if (session.role() === required) {
      return true;
    }
    return router.createUrlTree([session.isStaff() ? '/queue' : '/my-claims']);
  };
}

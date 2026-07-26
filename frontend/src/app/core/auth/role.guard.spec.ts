import { TestBed } from '@angular/core/testing';
import { Router, UrlTree } from '@angular/router';
import { provideRouter } from '@angular/router';
import { roleGuard } from './role.guard';
import { SessionService } from './session.service';

describe('roleGuard', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
  });

  function runGuard(required: 'CLAIMANT' | 'STAFF') {
    return TestBed.runInInjectionContext(
      () => roleGuard(required)(null as never, null as never),
    );
  }

  it('lets a claimant into claimant routes', () => {
    expect(runGuard('CLAIMANT')).toBeTrue();
  });

  it('redirects a claimant away from staff routes', () => {
    const result = runGuard('STAFF');

    expect(result).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/my-claims');
  });

  it('redirects a staff user away from claimant routes', () => {
    TestBed.inject(SessionService).signInAs('officer-dan', 'STAFF');

    const result = runGuard('CLAIMANT');

    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/queue');
  });
});

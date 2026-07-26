import { TestBed } from '@angular/core/testing';
import { SessionService } from './session.service';

describe('SessionService', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [SessionService] });
  });

  it('starts as a claimant when nothing is stored', () => {
    const session = TestBed.inject(SessionService);

    expect(session.role()).toBe('CLAIMANT');
    expect(session.isStaff()).toBeFalse();
  });

  it('remembers the signed-in user across a reload', () => {
    TestBed.inject(SessionService).signInAs('officer-dan', 'STAFF');

    // A fresh instance stands in for a page refresh.
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [SessionService] });

    expect(TestBed.inject(SessionService).role()).toBe('STAFF');
    expect(TestBed.inject(SessionService).userId()).toBe('officer-dan');
  });

  it('falls back to a claimant session when the stored value is corrupt', () => {
    localStorage.setItem('chubb.claims.session', 'not json');
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [SessionService] });

    // A bad storage entry should not white-screen the application shell.
    expect(TestBed.inject(SessionService).role()).toBe('CLAIMANT');
  });
});

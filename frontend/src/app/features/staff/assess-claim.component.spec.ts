import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AssessClaimComponent } from './assess-claim.component';
import { ClaimDetail } from '../../core/models/claim.models';

/**
 * The behaviour worth testing on this screen is not that it renders — it is that the available
 * actions come from the server's allowedTransitions and nowhere else. If that ever regresses to
 * a hard-coded list, officers get buttons the domain will refuse.
 */
describe('AssessClaimComponent', () => {
  let http: HttpTestingController;

  const detail = (overrides: Partial<ClaimDetail> = {}): ClaimDetail => ({
    summary: {
      id: 'claim-1',
      policyNumber: 'MOT-100234',
      type: 'MOTOR',
      status: 'TRIAGED',
      incidentDate: '2026-03-10',
      estimatedLoss: { amount: '8400.00', currency: 'AUD' },
      reserve: { amount: '9000.00', currency: 'AUD' },
      assignedOfficerId: null,
      submittedAt: '2026-03-11T00:00:00Z',
      lastUpdatedAt: '2026-03-11T00:00:00Z',
    },
    description: 'Rear-ended at a roundabout.',
    location: 'Parramatta NSW',
    settlementAmount: null,
    outcomeReason: null,
    outstandingQuestion: null,
    allowedTransitions: ['ASSIGNED', 'REJECTED'],
    ...overrides,
  });

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AssessClaimComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function render(claim: ClaimDetail) {
    const fixture = TestBed.createComponent(AssessClaimComponent);
    fixture.componentRef.setInput('claimId', 'claim-1');
    fixture.detectChanges();
    http.expectOne('/api/staff/claims/claim-1').flush(claim);
    fixture.detectChanges();
    return fixture;
  }

  it('offers only the transitions the server permits', async () => {
    const fixture = render(detail());
    await fixture.whenStable();
    fixture.detectChanges();

    const component = fixture.componentInstance;
    expect(component.can('ASSIGNED')).toBeTrue();
    expect(component.can('REJECTED')).toBeTrue();
    // Not offered: the claim has not been assessed, so approval is not a legal move yet.
    expect(component.can('APPROVED')).toBeFalse();
    expect(component.can('SETTLED')).toBeFalse();
  });

  it('offers settlement once the claim is approved', async () => {
    const fixture = render(detail({ allowedTransitions: ['SETTLED'] }));
    await fixture.whenStable();

    expect(fixture.componentInstance.can('SETTLED')).toBeTrue();
    expect(fixture.componentInstance.can('ASSIGNED')).toBeFalse();
  });

  it('offers nothing on a closed claim', async () => {
    const fixture = render(detail({ allowedTransitions: [] }));
    await fixture.whenStable();

    const component = fixture.componentInstance;
    expect(component.can('APPROVED')).toBeFalse();
    expect(component.can('REJECTED')).toBeFalse();
    expect(component.can('SETTLED')).toBeFalse();
  });

  it('surfaces the server message when an action is refused', async () => {
    const fixture = render(detail());
    const component = fixture.componentInstance;

    component.run(component.api.assignToMe('claim-1'));
    http.expectOne('/api/staff/claims/claim-1/assignment').flush(
      { code: 'INVALID_CLAIM_TRANSITION', message: 'cannot move claim from TRIAGED to SETTLED' },
      { status: 409, statusText: 'Conflict' },
    );

    // The officer needs to know why, not just that something failed.
    expect(component.error()).toContain('cannot move claim');
  });
});

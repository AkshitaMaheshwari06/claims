import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ClaimsApiService } from './claims-api.service';
import { SubmitClaimRequest } from '../models/claim.models';

/**
 * Verifies the URLs, verbs and headers the backend actually expects. These are the details that
 * break silently — a wrong path returns a 404 that a component may well swallow — so they are
 * asserted explicitly rather than assumed.
 */
describe('ClaimsApiService', () => {
  let service: ClaimsApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [ClaimsApiService, provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ClaimsApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends the idempotency key when lodging a claim', () => {
    const request: SubmitClaimRequest = {
      policyNumber: 'MOT-100234',
      type: 'MOTOR',
      incidentDate: '2026-03-10',
      description: 'Rear-ended at a roundabout.',
      location: 'Parramatta NSW',
      estimatedLoss: '8400.00',
      currency: 'AUD',
    };

    service.submitClaim(request, 'key-1').subscribe();

    const call = http.expectOne('/api/claimant/claims');
    expect(call.request.method).toBe('POST');
    // Without this header the backend would create a fresh claim on every retry.
    expect(call.request.headers.get('Idempotency-Key')).toBe('key-1');
    call.flush({ id: 'claim-1' });
  });

  it('fetches the claimant\'s own claims', () => {
    service.myClaims().subscribe();

    const call = http.expectOne('/api/claimant/claims');
    expect(call.request.method).toBe('GET');
    call.flush([]);
  });

  it('fetches the shared intake queue', () => {
    service.intakeQueue().subscribe();

    http.expectOne('/api/staff/claims/queue').flush([]);
  });

  it('posts an assignment with no body so the server assigns the caller', () => {
    service.assignToMe('claim-1').subscribe();

    const call = http.expectOne('/api/staff/claims/claim-1/assignment');
    expect(call.request.body).toBeNull();
    call.flush(null);
  });

  it('sends amount and currency together on triage', () => {
    service.triage('claim-1', '9000.00', 'AUD').subscribe();

    const call = http.expectOne('/api/staff/claims/claim-1/triage');
    // Sending a bare number would leave the server guessing which of six markets this is.
    expect(call.request.body).toEqual({ amount: '9000.00', currency: 'AUD' });
    call.flush(null);
  });

  it('sends the approved settlement amount', () => {
    service.approve('claim-1', '7500.00', 'AUD').subscribe();

    const call = http.expectOne('/api/staff/claims/claim-1/approval');
    expect(call.request.body).toEqual({ amount: '7500.00', currency: 'AUD' });
    call.flush(null);
  });

  it('sends a reason when rejecting', () => {
    service.reject('claim-1', 'Policy lapsed.').subscribe();

    const call = http.expectOne('/api/staff/claims/claim-1/rejection');
    expect(call.request.body).toEqual({ text: 'Policy lapsed.' });
    call.flush(null);
  });

  it('requests exposure for a named market', () => {
    service.exposure('SGD').subscribe();

    const call = http.expectOne((r) => r.url === '/api/manager/exposure');
    expect(call.request.params.get('currency')).toBe('SGD');
    call.flush({});
  });

  it('defaults the exposure market to AUD', () => {
    service.exposure().subscribe();

    const call = http.expectOne((r) => r.url === '/api/manager/exposure');
    expect(call.request.params.get('currency')).toBe('AUD');
    call.flush({});
  });

  it('fetches the team workload', () => {
    service.workload().subscribe();

    http.expectOne('/api/manager/workload').flush({});
  });
});

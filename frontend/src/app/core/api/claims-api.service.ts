import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ClaimDetail,
  ClaimSummary,
  ExposureSnapshot,
  SubmitClaimRequest,
  TeamWorkload,
} from '../models/claim.models';

/**
 * The single place that knows the shape of the backend API.
 *
 * Components never build a URL. That keeps the contract in one reviewable file and means a
 * change to a route breaks one class rather than eight templates.
 */
@Injectable({ providedIn: 'root' })
export class ClaimsApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api';

  // -------------------------------------------------------------------- claimant

  /**
   * Lodges a claim. The idempotency key is generated per submission attempt and reused on
   * retry, so a double-tap or a dropped response cannot create two claims for one incident.
   */
  submitClaim(request: SubmitClaimRequest, idempotencyKey: string): Observable<{ id: string }> {
    return this.http.post<{ id: string }>(`${this.base}/claimant/claims`, request, {
      headers: { 'Idempotency-Key': idempotencyKey },
    });
  }

  myClaims(): Observable<ClaimSummary[]> {
    return this.http.get<ClaimSummary[]>(`${this.base}/claimant/claims`);
  }

  trackClaim(claimId: string): Observable<ClaimDetail> {
    return this.http.get<ClaimDetail>(`${this.base}/claimant/claims/${claimId}`);
  }

  supplyInformation(claimId: string, text: string): Observable<void> {
    return this.http.post<void>(`${this.base}/claimant/claims/${claimId}/information`, { text });
  }

  // ----------------------------------------------------------------------- staff

  intakeQueue(): Observable<ClaimSummary[]> {
    return this.http.get<ClaimSummary[]>(`${this.base}/staff/claims/queue`);
  }

  myWorkload(): Observable<ClaimSummary[]> {
    return this.http.get<ClaimSummary[]>(`${this.base}/staff/claims/mine`);
  }

  claimDetail(claimId: string): Observable<ClaimDetail> {
    return this.http.get<ClaimDetail>(`${this.base}/staff/claims/${claimId}`);
  }

  triage(claimId: string, amount: string, currency: string): Observable<void> {
    return this.http.post<void>(`${this.base}/staff/claims/${claimId}/triage`, { amount, currency });
  }

  /** No body: the server assigns the claim to whoever is calling. */
  assignToMe(claimId: string): Observable<void> {
    return this.http.post<void>(`${this.base}/staff/claims/${claimId}/assignment`, null);
  }

  beginAssessment(claimId: string): Observable<void> {
    return this.http.post<void>(`${this.base}/staff/claims/${claimId}/assessment`, null);
  }

  requestInformation(claimId: string, text: string): Observable<void> {
    return this.http.post<void>(`${this.base}/staff/claims/${claimId}/information-request`, { text });
  }

  approve(claimId: string, amount: string, currency: string): Observable<void> {
    return this.http.post<void>(`${this.base}/staff/claims/${claimId}/approval`, { amount, currency });
  }

  reject(claimId: string, text: string): Observable<void> {
    return this.http.post<void>(`${this.base}/staff/claims/${claimId}/rejection`, { text });
  }

  settle(claimId: string): Observable<void> {
    return this.http.post<void>(`${this.base}/staff/claims/${claimId}/settlement`, null);
  }

  // --------------------------------------------------------------------- manager

  exposure(currency = 'AUD'): Observable<ExposureSnapshot> {
    return this.http.get<ExposureSnapshot>(`${this.base}/manager/exposure`, {
      params: { currency },
    });
  }

  workload(): Observable<TeamWorkload> {
    return this.http.get<TeamWorkload>(`${this.base}/manager/workload`);
  }
}

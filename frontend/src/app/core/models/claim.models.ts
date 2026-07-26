/**
 * Types mirroring the backend's OpenAPI contract.
 *
 * Hand-written for this build. In a longer-lived codebase these would be generated from
 * /v3/api-docs as a build step so the two tiers cannot silently drift — see ADR-005 — but
 * generating them was not worth the setup cost inside the time box, and the surface is small
 * enough that a mismatch shows up immediately in the specs.
 */

export type ClaimStatus =
  | 'SUBMITTED'
  | 'TRIAGED'
  | 'ASSIGNED'
  | 'UNDER_ASSESSMENT'
  | 'INFO_REQUESTED'
  | 'APPROVED'
  | 'REJECTED'
  | 'SETTLED';

export type ClaimType = 'MOTOR' | 'PROPERTY';

export interface MoneyView {
  amount: string | number;
  currency: string;
}

export interface ClaimSummary {
  id: string;
  policyNumber: string;
  type: ClaimType;
  status: ClaimStatus;
  incidentDate: string;
  estimatedLoss: MoneyView;
  reserve: MoneyView;
  assignedOfficerId: string | null;
  submittedAt: string;
  lastUpdatedAt: string;
}

export interface ClaimDetail {
  summary: ClaimSummary;
  description: string;
  location: string;
  settlementAmount: MoneyView | null;
  outcomeReason: string | null;
  outstandingQuestion: string | null;
  /**
   * Supplied by the server. The client renders the buttons this list permits instead of
   * re-implementing the state machine in TypeScript, where it would drift from the domain the
   * first time a lifecycle rule changes.
   */
  allowedTransitions: ClaimStatus[];
}

export interface SubmitClaimRequest {
  policyNumber: string;
  type: ClaimType;
  incidentDate: string;
  description: string;
  location: string;
  estimatedLoss: string;
  currency: string;
}

export interface ExposureSnapshot {
  currency: string;
  totalOutstanding: MoneyView;
  openClaimCount: number;
  byStatus: Partial<Record<ClaimStatus, MoneyView>>;
  byType: Partial<Record<ClaimType, MoneyView>>;
}

export interface TeamWorkload {
  openClaimsPerOfficer: Record<string, number>;
  unassignedCount: number;
  awaitingClaimantCount: number;
  oldestUntouchedHours: number;
}

export interface ApiError {
  code: string;
  message: string;
  timestamp: string;
}

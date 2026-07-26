import { Component, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ClaimsApiService } from '../../core/api/claims-api.service';
import { ClaimDetail } from '../../core/models/claim.models';

/** A single claim from the claimant's side, including anything we have asked them for. */
@Component({
  selector: 'app-track-claim',
  standalone: true,
  imports: [DatePipe, FormsModule],
  template: `
    @if (claim(); as detail) {
      <h1>Claim {{ detail.summary.policyNumber }}</h1>
      <p class="lede">
        Reported {{ detail.summary.submittedAt | date: 'd MMM yyyy' }} ·
        <span class="status {{ detail.summary.status }}">{{ detail.summary.status }}</span>
      </p>

      <div class="card">
        <p><strong>What happened:</strong> {{ detail.description }}</p>
        <p><strong>Where:</strong> {{ detail.location }}</p>
        @if (detail.settlementAmount) {
          <p><strong>Settlement:</strong>
            {{ detail.settlementAmount.currency }} {{ detail.settlementAmount.amount }}</p>
        }
        @if (detail.outcomeReason) {
          <p><strong>Outcome:</strong> {{ detail.outcomeReason }}</p>
        }
      </div>

      @if (detail.outstandingQuestion) {
        <h2>We need something from you</h2>
        <div class="card">
          <p>{{ detail.outstandingQuestion }}</p>
          <label for="answer">Your response</label>
          <textarea id="answer" name="answer" rows="3" [(ngModel)]="response"></textarea>
          <div class="actions">
            <button (click)="reply()" [disabled]="!response.trim()">Send response</button>
          </div>
        </div>
      }
    } @else {
      <p class="empty">{{ error() ?? 'Loading…' }}</p>
    }
  `,
})
export class TrackClaimComponent {
  private readonly api = inject(ClaimsApiService);

  /** Bound from the route by withComponentInputBinding. */
  readonly claimId = input.required<string>();

  readonly claim = signal<ClaimDetail | null>(null);
  readonly error = signal<string | null>(null);
  response = '';

  constructor() {
    // Deferred to a microtask so the routed input is bound before the first fetch.
    queueMicrotask(() => this.load());
  }

  private load(): void {
    this.api.trackClaim(this.claimId()).subscribe({
      next: (detail) => this.claim.set(detail),
      error: () => this.error.set('We could not find that claim.'),
    });
  }

  reply(): void {
    this.api.supplyInformation(this.claimId(), this.response).subscribe({
      next: () => {
        this.response = '';
        this.load();
      },
      error: () => this.error.set('We could not send that response.'),
    });
  }
}

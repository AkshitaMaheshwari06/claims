import { Component, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ClaimsApiService } from '../../core/api/claims-api.service';
import { ClaimDetail, ClaimStatus } from '../../core/models/claim.models';

/**
 * The assessment screen. Every action here is driven by `allowedTransitions` from the server,
 * so the buttons an officer sees are exactly the moves the domain will accept. Hard-coding the
 * state machine in this template would mean maintaining it in two languages and discovering
 * the drift as a 409 in production.
 */
@Component({
  selector: 'app-assess-claim',
  standalone: true,
  imports: [FormsModule],
  template: `
    @if (claim(); as detail) {
      <h1>{{ detail.summary.policyNumber }}</h1>
      <p class="lede">
        {{ detail.summary.type }} ·
        <span class="status {{ detail.summary.status }}">{{ detail.summary.status }}</span> ·
        reserve {{ detail.summary.reserve.currency }} {{ detail.summary.reserve.amount }}
      </p>

      <div class="card">
        <p><strong>Incident:</strong> {{ detail.description }}</p>
        <p><strong>Location:</strong> {{ detail.location }}</p>
        <p><strong>Claimant estimate:</strong>
          {{ detail.summary.estimatedLoss.currency }} {{ detail.summary.estimatedLoss.amount }}</p>
        @if (detail.outstandingQuestion) {
          <p><strong>Waiting on claimant:</strong> {{ detail.outstandingQuestion }}</p>
        }
        @if (detail.outcomeReason) {
          <p><strong>Outcome:</strong> {{ detail.outcomeReason }}</p>
        }
      </div>

      @if (can('TRIAGED')) {
        <h2>Triage</h2>
        <div class="card">
          <label for="reserve">Opening reserve (AUD)</label>
          <input id="reserve" name="reserve" type="number" min="0" [(ngModel)]="amount" />
          <div class="actions">
            <button (click)="run(api.triage(claimId(), amount, 'AUD'))">Set reserve</button>
          </div>
        </div>
      }

      @if (can('APPROVED')) {
        <h2>Decision</h2>
        <div class="card">
          <label for="settlement">Settlement amount (AUD)</label>
          <input id="settlement" name="settlement" type="number" min="0" [(ngModel)]="amount" />
          <label for="note">Reason (required to decline)</label>
          <textarea id="note" name="note" rows="2" [(ngModel)]="note"></textarea>
          <div class="actions">
            <button (click)="run(api.approve(claimId(), amount, 'AUD'))">Approve</button>
            <button class="secondary" (click)="run(api.requestInformation(claimId(), note))">
              Ask the claimant for more
            </button>
          </div>
        </div>
      }

      <div class="actions">
        @if (can('ASSIGNED')) {
          <button (click)="run(api.assignToMe(claimId()))">Assign to me</button>
        }
        @if (can('UNDER_ASSESSMENT')) {
          <button (click)="run(api.beginAssessment(claimId()))">Start assessing</button>
        }
        @if (can('SETTLED')) {
          <button (click)="run(api.settle(claimId()))">Mark as paid</button>
        }
        @if (can('REJECTED')) {
          <button class="secondary" (click)="run(api.reject(claimId(), note))" [disabled]="!note.trim()">
            Decline
          </button>
        }
      </div>

      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    } @else {
      <p class="empty">Loading…</p>
    }
  `,
})
export class AssessClaimComponent {
  readonly api = inject(ClaimsApiService);

  readonly claimId = input.required<string>();

  readonly claim = signal<ClaimDetail | null>(null);
  readonly error = signal<string | null>(null);
  private readonly allowed = computed(() => this.claim()?.allowedTransitions ?? []);

  amount = '';
  note = '';

  constructor() {
    queueMicrotask(() => this.load());
  }

  can(status: ClaimStatus): boolean {
    return this.allowed().includes(status);
  }

  /** Runs an action, then reloads so the buttons reflect the claim's new state. */
  run(action: { subscribe: (observer: { next: () => void; error: (e: unknown) => void }) => void }): void {
    this.error.set(null);
    action.subscribe({
      next: () => {
        this.note = '';
        this.load();
      },
      error: (response: any) =>
        this.error.set(response?.error?.message ?? 'That action was not accepted.'),
    });
  }

  private load(): void {
    this.api.claimDetail(this.claimId()).subscribe({
      next: (detail) => this.claim.set(detail),
      error: () => this.error.set('We could not load that claim.'),
    });
  }
}

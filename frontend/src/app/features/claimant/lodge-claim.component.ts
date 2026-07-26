import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { ClaimsApiService } from '../../core/api/claims-api.service';
import { ClaimType } from '../../core/models/claim.models';

/** Incident reporting: the claimant's entry point into the whole process. */
@Component({
  selector: 'app-lodge-claim',
  standalone: true,
  imports: [FormsModule],
  template: `
    <h1>Report an incident</h1>
    <p class="lede">Tell us what happened. You can add documents once a claim is open.</p>

    <div class="card">
      <label for="policy">Policy number</label>
      <input id="policy" name="policy" [(ngModel)]="policyNumber" />

      <label for="type">What was damaged?</label>
      <select id="type" name="type" [(ngModel)]="type">
        <option value="MOTOR">A vehicle</option>
        <option value="PROPERTY">A property</option>
      </select>

      <label for="date">When did it happen?</label>
      <input id="date" name="date" type="date" [max]="today" [(ngModel)]="incidentDate" />

      <label for="location">Where did it happen?</label>
      <input id="location" name="location" [(ngModel)]="location" />

      <label for="description">What happened?</label>
      <textarea id="description" name="description" rows="4" [(ngModel)]="description"></textarea>

      <label for="estimate">Roughly what do you think the damage is worth? (AUD)</label>
      <input id="estimate" name="estimate" type="number" min="0" [(ngModel)]="estimatedLoss" />

      <div class="actions">
        <button (click)="submit()" [disabled]="submitting()">
          {{ submitting() ? 'Submitting…' : 'Report incident' }}
        </button>
      </div>

      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    </div>
  `,
})
export class LodgeClaimComponent {
  private readonly api = inject(ClaimsApiService);
  private readonly router = inject(Router);

  readonly today = new Date().toISOString().slice(0, 10);

  policyNumber = '';
  type: ClaimType = 'MOTOR';
  incidentDate = this.today;
  location = '';
  description = '';
  estimatedLoss = '';

  readonly submitting = signal(false);
  readonly error = signal<string | null>(null);

  /**
   * Generated once per attempt and reused if the user retries after a failure, so a flaky
   * connection cannot turn one incident into two claims. A fresh key is only minted after a
   * submission actually succeeds.
   */
  private idempotencyKey = crypto.randomUUID();

  submit(): void {
    this.submitting.set(true);
    this.error.set(null);

    this.api
      .submitClaim(
        {
          policyNumber: this.policyNumber,
          type: this.type,
          incidentDate: this.incidentDate,
          description: this.description,
          location: this.location,
          estimatedLoss: this.estimatedLoss || '0',
          currency: 'AUD',
        },
        this.idempotencyKey,
      )
      .subscribe({
        next: () => {
          this.idempotencyKey = crypto.randomUUID();
          this.router.navigate(['/my-claims']);
        },
        error: (response) => {
          this.submitting.set(false);
          this.error.set(response?.error?.message ?? 'We could not submit that. Please try again.');
        },
      });
  }
}

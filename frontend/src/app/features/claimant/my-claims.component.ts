import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ClaimsApiService } from '../../core/api/claims-api.service';
import { ClaimSummary } from '../../core/models/claim.models';

/** The claimant's list of claims — the answer to "what is happening with my claim?". */
@Component({
  selector: 'app-my-claims',
  standalone: true,
  imports: [DatePipe, RouterLink],
  template: `
    <h1>My claims</h1>
    <p class="lede">Everything you have reported to us, and where each one has got to.</p>

    @if (loading()) {
      <p class="empty">Loading…</p>
    } @else if (claims().length === 0) {
      <p class="empty">You have not reported any incidents yet.</p>
    } @else {
      <table>
        <thead>
          <tr>
            <th>Policy</th><th>Type</th><th>Incident</th><th>Status</th><th></th>
          </tr>
        </thead>
        <tbody>
          @for (claim of claims(); track claim.id) {
            <tr>
              <td>{{ claim.policyNumber }}</td>
              <td>{{ claim.type }}</td>
              <td>{{ claim.incidentDate | date: 'd MMM yyyy' }}</td>
              <td><span class="status {{ claim.status }}">{{ label(claim.status) }}</span></td>
              <td><a [routerLink]="['/my-claims', claim.id]">View</a></td>
            </tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class MyClaimsComponent {
  private readonly api = inject(ClaimsApiService);

  readonly claims = signal<ClaimSummary[]>([]);
  readonly loading = signal(true);

  constructor() {
    this.api.myClaims().subscribe({
      next: (claims) => {
        this.claims.set(claims);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  /**
   * Claimants should not be shown our internal vocabulary. "UNDER_ASSESSMENT" is a state name;
   * "Being assessed" is an answer to the question they came here to ask.
   */
  label(status: ClaimSummary['status']): string {
    const labels: Record<ClaimSummary['status'], string> = {
      SUBMITTED: 'Received',
      TRIAGED: 'Received',
      ASSIGNED: 'With an assessor',
      UNDER_ASSESSMENT: 'Being assessed',
      INFO_REQUESTED: 'We need something from you',
      APPROVED: 'Approved',
      REJECTED: 'Declined',
      SETTLED: 'Paid',
    };
    return labels[status];
  }
}

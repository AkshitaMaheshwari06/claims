import { Component, inject, signal } from '@angular/core';
import { KeyValuePipe } from '@angular/common';
import { ClaimsApiService } from '../../core/api/claims-api.service';
import { ExposureSnapshot, TeamWorkload } from '../../core/models/claim.models';

/**
 * Manager view. Two questions: how much are we on the hook for, and is the team keeping up?
 *
 * "Oldest untouched" is given equal weight to the totals on purpose — a team can have a
 * comfortable open-claim count and still have something that has been sitting for a week.
 */
@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [KeyValuePipe],
  template: `
    <h1>Claims dashboard</h1>

    @if (exposure(); as snapshot) {
      <h2>Outstanding liability ({{ snapshot.currency }})</h2>
      <div class="grid">
        <div class="card">
          <div class="metric">{{ snapshot.totalOutstanding.amount }}</div>
          <div class="metric-label">Total reserved</div>
        </div>
        <div class="card">
          <div class="metric">{{ snapshot.openClaimCount }}</div>
          <div class="metric-label">Open claims</div>
        </div>
      </div>

      <h2>By status</h2>
      <table>
        <tbody>
          @for (entry of snapshot.byStatus | keyvalue; track entry.key) {
            <tr><td>{{ entry.key }}</td><td>{{ entry.value?.amount }}</td></tr>
          }
        </tbody>
      </table>
    }

    @if (workload(); as team) {
      <h2>Team workload</h2>
      <div class="grid">
        <div class="card">
          <div class="metric">{{ team.unassignedCount }}</div>
          <div class="metric-label">Waiting to be picked up</div>
        </div>
        <div class="card">
          <div class="metric">{{ team.awaitingClaimantCount }}</div>
          <div class="metric-label">Waiting on the claimant</div>
        </div>
        <div class="card">
          <div class="metric">{{ team.oldestUntouchedHours }}h</div>
          <div class="metric-label">Oldest claim waiting on us</div>
        </div>
      </div>

      <h2>Per officer</h2>
      <table>
        <tbody>
          @for (entry of team.openClaimsPerOfficer | keyvalue; track entry.key) {
            <tr><td>{{ entry.key }}</td><td>{{ entry.value }}</td></tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class DashboardComponent {
  private readonly api = inject(ClaimsApiService);

  readonly exposure = signal<ExposureSnapshot | null>(null);
  readonly workload = signal<TeamWorkload | null>(null);

  constructor() {
    this.api.exposure().subscribe((snapshot) => this.exposure.set(snapshot));
    this.api.workload().subscribe((team) => this.workload.set(team));
  }
}

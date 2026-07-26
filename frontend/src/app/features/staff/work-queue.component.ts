import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ClaimsApiService } from '../../core/api/claims-api.service';
import { ClaimSummary } from '../../core/models/claim.models';

/**
 * The claims officer's home screen: what is unowned, and what is already mine.
 *
 * Both lists on one page because that is the actual decision an officer makes each morning —
 * "do I have enough work, or should I pull more?" — and splitting them across two routes would
 * make that comparison take a navigation.
 */
@Component({
  selector: 'app-work-queue',
  standalone: true,
  imports: [DatePipe, RouterLink],
  template: `
    <h1>Work queue</h1>

    <h2>Unassigned ({{ queue().length }})</h2>
    @if (queue().length === 0) {
      <p class="empty">Nothing waiting to be picked up.</p>
    } @else {
      <table>
        <thead>
          <tr><th>Policy</th><th>Type</th><th>Reported</th><th>Status</th><th></th></tr>
        </thead>
        <tbody>
          @for (claim of queue(); track claim.id) {
            <tr>
              <td>{{ claim.policyNumber }}</td>
              <td>{{ claim.type }}</td>
              <td>{{ claim.submittedAt | date: 'd MMM' }}</td>
              <td><span class="status {{ claim.status }}">{{ claim.status }}</span></td>
              <td><a [routerLink]="['/assess', claim.id]">Open</a></td>
            </tr>
          }
        </tbody>
      </table>
    }

    <h2>Mine ({{ mine().length }})</h2>
    @if (mine().length === 0) {
      <p class="empty">You have no claims assigned.</p>
    } @else {
      <table>
        <thead>
          <tr><th>Policy</th><th>Reserve</th><th>Last touched</th><th>Status</th><th></th></tr>
        </thead>
        <tbody>
          @for (claim of mine(); track claim.id) {
            <tr>
              <td>{{ claim.policyNumber }}</td>
              <td>{{ claim.reserve.currency }} {{ claim.reserve.amount }}</td>
              <td>{{ claim.lastUpdatedAt | date: 'd MMM' }}</td>
              <td><span class="status {{ claim.status }}">{{ claim.status }}</span></td>
              <td><a [routerLink]="['/assess', claim.id]">Open</a></td>
            </tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class WorkQueueComponent {
  private readonly api = inject(ClaimsApiService);

  readonly queue = signal<ClaimSummary[]>([]);
  readonly mine = signal<ClaimSummary[]>([]);

  constructor() {
    this.api.intakeQueue().subscribe((claims) => this.queue.set(claims));
    this.api.myWorkload().subscribe((claims) => this.mine.set(claims));
  }
}

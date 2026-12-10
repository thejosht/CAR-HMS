import { Component, inject, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { RegistrationView } from '../../core/api-contract';
import { ApiService } from '../../core/api.service';
import { RequestState } from '../../core/request-state';
import { switchMap } from 'rxjs';

@Component({
  imports: [RouterLink],
  template: `
    <h2>My Sign-ups</h2>
    @if (state.error()) { <p class="error-banner">{{ state.error() }}</p> }
    @if (state.notice()) { <p class="success-banner">{{ state.notice() }}</p> }
    @if (state.busy()) { <p>Loading…</p> }
    @for (r of registrations(); track r.registrationId) {
      <article class="panel">
        <h3>{{ r.hikeTitle }} <span class="badge status">{{ r.status }}</span></h3>
        <p>{{ r.trailName }} · {{ r.startsAt.replace('T', ' ') }}</p>
        <p>{{ r.meetingPoint }} · Hike {{ r.hikeStatus.toLowerCase() }}</p>
        @if (r.waitlistPosition !== null) { <p>Waiting list position: {{ r.waitlistPosition }}</p> }
        @if (r.canCancel) {
          <button class="btn-outline" [disabled]="state.busy()" (click)="cancel(r.registrationId)">Cancel sign-up</button>
        }
      </article>
    } @empty {
      @if (!state.busy() && !state.error()) { <p>No registrations yet. <a routerLink="/browse">Browse hikes</a>.</p> }
    }
  `
})
export class RegistrationsComponent implements OnInit {
  private api = inject(ApiService);
  state = new RequestState();
  registrations = signal<RegistrationView[]>([]);

  ngOnInit() {
    this.state.run(this.api.registrations(), rows => this.registrations.set(rows));
  }

  cancel(id: string) {
    this.state.run(this.api.cancelSignup(id).pipe(switchMap(() => this.api.registrations())),
      rows => this.registrations.set(rows), 'Sign-up cancelled.');
  }
}

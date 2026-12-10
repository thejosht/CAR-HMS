import { Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { HIKE_SERVICE } from '../../core/hike.service.token';
import { HikeView } from '../../core/api-contract';
import { ApiService, errorMessage } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-hike-details',
  standalone: true,
  imports: [RouterLink],
  template: `
    <p><a routerLink="/browse">Back to hikes</a></p>
    @if (hike(); as h) {
      <section class="panel">
        <h2>{{ h.title }}</h2>
        <p>{{ h.trailName }} · Organized by {{ h.organizerName }}</p>
        <p>
          <span class="badge status">{{ h.status }}</span>
          <span class="badge">{{ h.difficulty }}</span>
        </p>
        <dl class="facts">
          <dt>Date &amp; time</dt><dd>{{ h.startsAt.replace('T', ' ') }}</dd>
          <dt>Duration</dt><dd>{{ h.expectedDurationMinutes }} minutes</dd>
          <dt>Places left</dt><dd>{{ h.remainingPlaces }} of {{ h.capacity }}</dd>
          <dt>Deadline</dt><dd>{{ h.registrationDeadline.replace('T', ' ') }}</dd>
          <dt>Meeting point</dt><dd>{{ h.meetingPoint }}</dd>
        </dl>
        <p>{{ h.description }}</p>
        @if (!auth.isAuthenticated()) {
          <a routerLink="/login">Log in to sign up</a>
        } @else if (auth.hasRole('HIKER') && !notice()) {
          @if (h.matchesHikerSkill === false) { <p>This hike is above your skill level.</p> }
          <button [disabled]="busy() || !h.canRegister" (click)="signup(h.hikeId)">
            {{ h.status === 'FULL' ? 'Join waiting list' : 'Sign up' }}
          </button>
        }
      </section>
    } @else if (loading()) {
      <p>Loading…</p>
    } @else if (!error() && !notice()) {
      <p>This hike is no longer available.</p>
    }
    @if (notice()) { <p class="success-banner">{{ notice() }} <a routerLink="/me/signups">My sign-ups</a></p> }
    @if (error()) { <p class="error-banner">{{ error() }}</p> }
  `
})
export class HikeDetailsComponent implements OnInit {
  private svc = inject(HIKE_SERVICE);
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);
  auth = inject(AuthService);
  hike = signal<HikeView | null>(null);
  loading = signal(true);
  busy = signal(false);
  error = signal('');
  notice = signal('');

  ngOnInit() { this.load(); }

  load() {
    this.svc.get(this.route.snapshot.paramMap.get('id')!).subscribe({
      next: hike => { this.hike.set(hike); this.loading.set(false); },
      error: e => { this.error.set(errorMessage(e)); this.loading.set(false); }
    });
  }

  signup(id: string) {
    this.busy.set(true); this.error.set('');
    this.api.signup(id).subscribe({
      next: registration => {
        this.notice.set(registration.status === 'WAITLISTED'
          ? 'Added to waiting list. Position: ' + registration.waitlistPosition
          : 'Your registration is confirmed.');
        this.busy.set(false);
        this.load();
      },
      error: e => { this.error.set(errorMessage(e)); this.busy.set(false); }
    });
  }
}

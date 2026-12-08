import { Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { HIKE_SERVICE } from '../../core/hike.service.token';
import { HikeDetails } from '../../core/api-contract';

@Component({
  selector: 'app-hike-details',
  standalone: true,
  template: `
    @if (hike(); as h) {
      <h2>{{ h.title }}</h2>
      <p>{{ h.trailName }} · Organized by {{ h.organizerName }}</p>
      <p>
        <span class="badge">{{ h.status }}</span>
        <span class="badge">{{ h.difficulty }}</span>
      </p>
      <dl class="facts">
        <dt>Date &amp; time</dt><dd>{{ h.date }} · {{ h.startTime }}</dd>
        <dt>Duration</dt><dd>{{ h.duration }}</dd>
        <dt>Places left</dt><dd>{{ h.placesLeft }} of {{ h.maxParticipants }}</dd>
        <dt>Deadline</dt><dd>{{ h.deadline }}</dd>
        <dt>Meeting point</dt><dd>{{ h.meetingPoint }}</dd>
      </dl>
      <p>{{ h.description }}</p>
      <button>Sign up</button>
    } @else {
      <p>Loading…</p>
    }
  `
})
export class HikeDetailsComponent implements OnInit {
  private svc = inject(HIKE_SERVICE);
  private route = inject(ActivatedRoute);
  hike = signal<HikeDetails | null>(null);

  ngOnInit() {
    const id = this.route.snapshot.paramMap.get('id')!;
    this.svc.get(id).subscribe(h => this.hike.set(h));
  }
}
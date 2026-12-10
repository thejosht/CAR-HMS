import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HikeView } from '../../core/api-contract';
import { ApiService } from '../../core/api.service';
import { RequestState } from '../../core/request-state';
import { switchMap } from 'rxjs';

@Component({
  imports: [FormsModule],
  template: `
    <h2>Manage Hikes</h2>
    @if (state.error()) { <p class="error-banner">{{ state.error() }}</p> }
    @if (state.notice()) { <p class="success-banner">{{ state.notice() }}</p> }
    @for (h of hikes(); track h.hikeId) {
      <article class="panel">
        <h3>{{ h.title }} <span class="badge status">{{ h.status }}</span></h3>
        <p>{{ h.trailName }} · {{ h.startsAt.replace('T', ' ') }} · {{ h.remainingPlaces }} / {{ h.capacity }} places left</p>
        <p>Organizer: {{ h.organizerName }}</p>
        @if (h.canCancel) {
          <form class="inline-form" #form="ngForm" (ngSubmit)="cancel(h.hikeId)">
            <label>Cancellation reason <input name="reason" [(ngModel)]="reasons[h.hikeId]" required></label>
            <button type="submit" class="btn-outline" [disabled]="state.busy() || form.invalid">Cancel hike</button>
          </form>
        }
      </article>
    } @empty {
      @if (!state.busy() && !state.error()) { <p>No hikes to manage.</p> }
    }
  `
})
export class ManageHikesComponent implements OnInit {
  private api = inject(ApiService);
  state = new RequestState();
  hikes = signal<HikeView[]>([]);
  reasons: Record<string, string> = {};

  ngOnInit() { this.state.run(this.api.managedHikes(), hikes => this.hikes.set(hikes)); }
  cancel(id: string) {
    this.state.run(this.api.cancelHike(id, this.reasons[id]).pipe(switchMap(() => this.api.managedHikes())),
      hikes => this.hikes.set(hikes), 'Hike cancelled.');
  }
}

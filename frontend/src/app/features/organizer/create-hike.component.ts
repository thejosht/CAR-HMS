import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { CreateHikeInput, TrailView } from '../../core/api-contract';
import { ApiService } from '../../core/api.service';
import { RequestState } from '../../core/request-state';

@Component({
  imports: [FormsModule],
  template: `
    <h2>Create Hike</h2>
    @if (state.error()) { <p class="error-banner">{{ state.error() }}</p> }
    <form class="panel form-grid" #form="ngForm" (ngSubmit)="create()">
      <label>Title <input name="title" [(ngModel)]="input.title" required></label>
      <label>Trail
        <select name="trailId" [(ngModel)]="input.trailId" required>
          <option value="">Select a trail</option>
          @for (trail of trails(); track trail.trailId) {
            <option [value]="trail.trailId">{{ trail.name }} · {{ trail.difficulty }}</option>
          }
        </select>
      </label>
      @if (selectedTrail(); as trail) {
        <div class="full-width">
          <p>Difficulty: {{ trail.difficulty }}</p>
          <p>Meeting point: {{ trail.meetingPoint }}</p>
          <p>Open for hiking: {{ trail.opensOn }} to {{ trail.closesOn }}</p>
        </div>
      }
      <label>Start time (Ottawa) <input type="datetime-local" name="startsAt" [(ngModel)]="input.startsAt" required></label>
      <label>Registration deadline (Ottawa) <input type="datetime-local" name="registrationDeadline" [(ngModel)]="input.registrationDeadline" required></label>
      <label>Duration in minutes <input type="number" name="expectedDurationMinutes" [(ngModel)]="input.expectedDurationMinutes" min="1" required></label>
      <label>Capacity <input type="number" name="capacity" [(ngModel)]="input.capacity" min="1" required></label>
      <label class="full-width">Description <textarea name="description" [(ngModel)]="input.description" rows="4" required></textarea></label>
      <div class="actions"><button type="submit" [disabled]="state.busy() || form.invalid">Create hike</button></div>
    </form>
  `
})
export class CreateHikeComponent implements OnInit {
  private api = inject(ApiService);
  private router = inject(Router);
  state = new RequestState();
  trails = signal<TrailView[]>([]);
  input: CreateHikeInput = {
    title: '', description: '', trailId: '', startsAt: '', expectedDurationMinutes: 90,
    registrationDeadline: '', capacity: 10
  };

  selectedTrail() { return this.trails().find(t => t.trailId === this.input.trailId); }

  ngOnInit() { this.state.run(this.api.trails(), trails => this.trails.set(trails)); }
  create() { this.state.run(this.api.createHike(this.input), () => this.router.navigate(['/organizer/hikes'])); }
}

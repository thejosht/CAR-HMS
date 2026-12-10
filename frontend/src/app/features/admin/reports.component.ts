import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TrailUsageInput, TrailUsageView, TrailView } from '../../core/api-contract';
import { ApiService } from '../../core/api.service';
import { RequestState } from '../../core/request-state';

@Component({
  imports: [FormsModule],
  template: `
    <h2>Trail Usage Report</h2>
    @if (state.error()) { <p class="error-banner">{{ state.error() }}</p> }
    <form class="panel form-grid" #form="ngForm" (ngSubmit)="generate()">
      <label class="full-width">Trail
        <select name="trailId" [(ngModel)]="input.trailId" required>
          <option value="">Select a trail</option>
          @for (t of trails(); track t.trailId) { <option [value]="t.trailId">{{ t.name }} · {{ t.difficulty }}</option> }
        </select>
      </label>
      <label>From <input type="date" name="from" [(ngModel)]="input.from" required></label>
      <label>To <input type="date" name="to" [(ngModel)]="input.to" required></label>
      <div class="actions"><button type="submit" [disabled]="state.busy() || form.invalid">Generate report</button></div>
    </form>
    @if (report(); as r) {
      <section class="panel">
        <h3>{{ r.trailName }}</h3>
        <p>{{ r.from }} to {{ r.to }}</p>
        <dl class="facts">
          <dt>Hikes</dt><dd>{{ r.hikeCount }}</dd>
          <dt>Participants</dt><dd>{{ r.participantCount }}</dd>
          <dt>Cancelled hikes</dt><dd>{{ r.cancelledHikeCount }}</dd>
        </dl>
      </section>
    }
  `
})
export class ReportsComponent implements OnInit {
  private api = inject(ApiService);
  state = new RequestState();
  trails = signal<TrailView[]>([]);
  report = signal<TrailUsageView | null>(null);
  input: TrailUsageInput = { trailId: '', from: '', to: '' };
  ngOnInit() { this.state.run(this.api.trails(), trails => this.trails.set(trails)); }
  generate() {
    this.report.set(null);
    this.state.run(this.api.trailUsage(this.input), report => this.report.set(report));
  }
}

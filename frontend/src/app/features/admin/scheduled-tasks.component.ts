import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { RequestState } from '../../core/request-state';

@Component({
  imports: [FormsModule],
  template: `
    <h2>Scheduled Tasks</h2>
    <section class="panel">
      <p>Hike closures and reminders run automatically. In demo mode, you can also run them manually.</p>
      <label>Time (optional, ISO 8601 with offset)
        <input [(ngModel)]="now" placeholder="2026-12-09T18:00:00-05:00">
      </label>
      <p>Leave empty to use the current time. Changes will be saved.</p>
      <div class="actions">
        <button [disabled]="state.busy()" (click)="close()">Close expired hikes</button>
        <button [disabled]="state.busy()" (click)="remind()">Send reminders</button>
      </div>
    </section>
    @if (state.error()) { <p class="error-banner">{{ state.error() }}</p> }
    @if (state.notice()) { <p class="success-banner">{{ state.notice() }}</p> }
  `
})
export class ScheduledTasksComponent {
  private api = inject(ApiService);
  state = new RequestState();
  now = '';
  private time() { return this.now.trim() ? { now: this.now.trim() } : {}; }
  close() {
    this.state.run(this.api.closeHikes(this.time()), result =>
      this.state.notice.set('Hikes closed: ' + result.closedHikeIds.length));
  }
  remind() {
    this.state.run(this.api.reminders(this.time()), result =>
      this.state.notice.set('Reminders sent: ' + result.sent + ' · Queued: ' + result.queued));
  }
}

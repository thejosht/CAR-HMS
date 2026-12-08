import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HIKE_SERVICE } from '../../core/hike.service.token';
import { HikeSummary } from '../../core/api-contract';

@Component({
  selector: 'app-browse-hikes',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <h2>Browse Hikes</h2>
    <div class="filter-bar">
      <input [(ngModel)]="trail" placeholder="Search trail..." />
      <input type="date" [(ngModel)]="date" />
      <select [(ngModel)]="difficulty">
        <option value="">All difficulties</option>
        <option value="EASY">Easy</option>
        <option value="MODERATE">Moderate</option>
        <option value="HARD">Hard</option>
      </select>
      <button (click)="load()">Search</button>
    </div>

    @if (error()) { <div class="error-banner">{{ error() }}</div> }
    @if (loading()) { <div class="loading">Loading…</div> }

    <div class="hike-list">
      @for (hike of hikes(); track hike.id) {
        <article class="hike-card">
          <header>
            <h3>{{ hike.title }}</h3>
            <span class="badge">{{ hike.difficulty }}</span>
          </header>
          <p>{{ hike.trailName }} · {{ hike.date }} {{ hike.startTime }}</p>
          <p>Organizer: {{ hike.organizerName }}</p>
          <p>{{ hike.placesLeft }} places left</p>
          <a [routerLink]="['/hikes', hike.id]">View details</a>
        </article>
      } @empty {
        <div class="empty-state">
          <p>No hikes found</p>
          <button (click)="clear()">Clear filters</button>
        </div>
      }
    </div>
  `
})
export class BrowseHikesComponent implements OnInit {
  private svc = inject(HIKE_SERVICE);
  hikes = signal<HikeSummary[]>([]);
  loading = signal(false);
  error = signal<string | null>(null);
  trail = ''; date = ''; difficulty = '';

  ngOnInit() { this.load(); }

  load() {
    this.loading.set(true); this.error.set(null);
    this.svc.search({ trail: this.trail, date: this.date, difficulty: this.difficulty })
      .subscribe({
        next: data => { this.hikes.set(data); this.loading.set(false); },
        error: () => { this.error.set('Failed to load hikes'); this.loading.set(false); }
      });
  }

  clear() { this.trail = ''; this.date = ''; this.difficulty = ''; this.load(); }
}
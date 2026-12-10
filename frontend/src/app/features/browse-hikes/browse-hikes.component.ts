import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { HIKE_SERVICE } from '../../core/hike.service.token';
import { HikeView } from '../../core/api-contract';

@Component({
  selector: 'app-browse-hikes',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="header-row">
      <h2>Browse Hikes</h2>
      <p class="subtitle">Discover your next adventure in the Gatineau Park.</p>
    </div>

    <div class="filter-bar">
      <input [(ngModel)]="trail" placeholder="Search by trail name..." />
      <input type="date" [(ngModel)]="date" />
      <select [(ngModel)]="difficulty">
        <option value="">All difficulties</option>
        <option value="EASY">Easy</option>
        <option value="MODERATE">Moderate</option>
        <option value="DIFFICULT">Difficult</option>
        <option value="VERY_DIFFICULT">Very difficult</option>
      </select>
      @if (auth.hasRole('HIKER')) {
        <label class="checkbox"><input type="checkbox" [(ngModel)]="includeFull" (change)="load()"> Include full hikes</label>
      }
      <button (click)="load()">Search</button>
    </div>

    @if (error()) { <div class="error-banner">{{ error() }}</div> }
    @if (loading()) { <div class="loading-state">Loading hikes...</div> }

    <div class="hike-grid">
      @for (hike of hikes(); track hike.hikeId) {
        <article class="hike-card">
          <div class="card-header">
            <h3>{{ hike.title }}</h3>
            <span class="badge" [ngClass]="hike.difficulty.toLowerCase()">
              {{ hike.difficulty }}
            </span>
          </div>
          
          <div class="card-body">
            <p class="trail-name">📍 {{ hike.trailName }}</p>
            <p class="meta">📅 {{ hike.startsAt.replace("T", " ") }}</p>
            <p class="meta">👤 Organizer: {{ hike.organizerName }}</p>
            <p class="spots" [class.low]="hike.remainingPlaces <= 3">
              {{ hike.status === "FULL" ? "Waiting list" : hike.remainingPlaces + " places left" }}
            </p>
          </div>

          <div class="card-footer">
            <a [routerLink]="['/hikes', hike.hikeId]" class="view-btn">View details</a>
          </div>
        </article>
      } @empty {
        @if (!loading() && !error()) { <div class="empty-state">
          <p>No hikes found matching your criteria.</p>
          <button class="btn-outline" (click)="clear()">Clear filters</button>
        </div> }
      }
    </div>
  `,
  styles: [`
    .header-row {
      margin-bottom: 2rem;
    }
    .subtitle {
      color: var(--text-muted);
      margin-top: -0.5rem;
    }
    .filter-bar {
      display: flex;
      flex-wrap: wrap;
      gap: 1rem;
      background: var(--surface);
      padding: 1rem;
      border-radius: var(--radius);
      box-shadow: var(--shadow);
      margin-bottom: 2rem;
    }
    .filter-bar input, .filter-bar select {
      flex: 1;
    }
    .filter-bar button {
      padding: 0 1.5rem;
      background-color: var(--primary);
    }
    .hike-grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(min(320px, 100%), 1fr));
      gap: 1.5rem;
    }
    .hike-card {
      background: var(--surface);
      border-radius: var(--radius);
      box-shadow: var(--shadow);
      overflow: hidden;
      display: flex;
      flex-direction: column;
      transition: transform 0.2s, box-shadow 0.2s;
      border: 1px solid var(--border);
    }
    .hike-card:hover {
      transform: translateY(-2px);
      box-shadow: var(--shadow-md);
    }
    .card-header {
      padding: 1.25rem 1.25rem 0.5rem;
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      gap: 1rem;
    }
    .card-header h3 {
      margin: 0;
      font-size: 1.2rem;
    }
    .card-body {
      padding: 0 1.25rem;
      flex-grow: 1;
    }
    .card-body p {
      margin: 0.5rem 0;
      color: var(--text-muted);
      font-size: 0.95rem;
    }
    .trail-name {
      color: var(--text-main) !important;
      font-weight: 500;
    }
    .spots {
      font-weight: 600;
      color: var(--accent) !important;
      margin-top: 1rem !important;
    }
    .spots.low {
      color: var(--danger) !important;
    }
    .card-footer {
      padding: 1.25rem;
      border-top: 1px solid var(--border);
      margin-top: 1rem;
      text-align: right;
    }
    .view-btn {
      display: inline-block;
      text-decoration: none;
      background-color: var(--primary);
      color: white;
      padding: 0.5rem 1rem;
      border-radius: var(--radius);
      font-weight: 500;
      font-size: 0.9rem;
      transition: background-color 0.2s;
    }
    .view-btn:hover {
      background-color: var(--primary-light);
    }
    .empty-state {
      grid-column: 1 / -1;
      text-align: center;
      padding: 3rem;
      background: var(--surface);
      border-radius: var(--radius);
      border: 1px dashed var(--border);
    }
    .loading-state {
      padding: 2rem;
      text-align: center;
      color: var(--text-muted);
    }
  `]
})
export class BrowseHikesComponent implements OnInit {
  auth = inject(AuthService);
  includeFull = false;
  private svc = inject(HIKE_SERVICE);
  hikes = signal<HikeView[]>([]);
  loading = signal(false);
  error = signal<string | null>(null);
  trail = ''; date = ''; difficulty = '';

  ngOnInit() { this.load(); }

  load() {
    this.loading.set(true); this.error.set(null);
    this.svc.search({ trail: this.trail, date: this.date, difficulty: this.difficulty, includeFull: this.includeFull })
      .subscribe({
        next: data => { this.hikes.set(data); this.loading.set(false); },
        error: () => { this.error.set('Failed to load hikes'); this.loading.set(false); }
      });
  }

  clear() { this.trail = ''; this.date = ''; this.difficulty = ''; this.load(); }
}
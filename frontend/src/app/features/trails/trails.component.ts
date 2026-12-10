import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TrailService } from '../../core/trail.service';
import { Trail } from '../../core/trail.model';

@Component({
  selector: 'app-trails',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './trails.component.html',
  styleUrls: ['./trails.component.css']
})
export class TrailsComponent implements OnInit {
  trails = signal<Trail[]>([]);
  loading = signal(true);
  error = signal<string | null>(null);

  constructor(private trailService: TrailService) {}

  ngOnInit(): void {
    this.trailService.getTrails().subscribe({
      next: (data) => {
        this.trails.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Failed to load trails. Please try again later.');
        this.loading.set(false);
      }
    });
  }

  getDifficultyClass(difficulty: string | undefined | null): string {
    if (!difficulty) return '';
    return difficulty.toLowerCase().replace('_', '-');
  }
}

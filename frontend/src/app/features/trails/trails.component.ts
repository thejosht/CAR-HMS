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
  // Use a signal for the trails list
  trails = signal<Trail[]>([]);
  loading = signal(true);
  error = signal<string | null>(null);

  constructor(private trailService: TrailService) {}

  ngOnInit(): void {
    this.trailService.getTrails().subscribe({
      next: (data) => {
        console.log('Data received from backend:', data); // Keep this for now to verify
        this.trails.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        console.error('Error fetching trails:', err);
        this.error.set('Failed to load trails. Please try again later.');
        this.loading.set(false);
      }
    });
  }

  getDifficultyClass(difficulty: string | undefined | null): string {
    if (!difficulty) return '';
    return difficulty.toLowerCase().replace('_', '-');
  }
}
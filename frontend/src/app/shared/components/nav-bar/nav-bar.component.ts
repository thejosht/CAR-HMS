import { Component, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../../core/auth.service';

@Component({
  selector: 'app-nav-bar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  template: `
    <nav>
      <div class="nav-inner">
        <div class="brand-group">
          <span class="brand">CAR-HMS</span>
          <span class="role-badge">{{ auth.currentUser()?.roles?.join(' / ') ?? 'VISITOR' }}</span>
        </div>

        <div class="links">
          <a routerLink="/browse" routerLinkActive="active">Browse Hikes</a>
          @if (auth.isAuthenticated()) {
            <a routerLink="/trails" routerLinkActive="active">Trails</a>
          }
          
          @if (!auth.isAuthenticated()) {
            <a routerLink="/login" routerLinkActive="active">Log In</a>
            <a routerLink="/register" routerLinkActive="active">Register</a>
          }
          
          @if (auth.hasRole('HIKER')) {
            <a routerLink="/me/signups" routerLinkActive="active">My Sign-ups</a>
            <a routerLink="/me/profile" routerLinkActive="active">My Profile</a>
          }
          
          @if (auth.hasRole('ORGANIZER')) {
            <a routerLink="/organizer/create" routerLinkActive="active">Create Hike</a>
          }

          @if (auth.hasRole('ORGANIZER') || auth.hasRole('ADMIN')) {
            <a routerLink="/organizer/hikes" routerLinkActive="active">Manage Hikes</a>
          }
          @if (auth.hasRole('ADMIN')) {
            <a routerLink="/admin/hikers" routerLinkActive="active">Members</a>
            <a routerLink="/admin/reports" routerLinkActive="active">Reports</a>
            <a routerLink="/admin/demo" routerLinkActive="active">Scheduled Tasks</a>
          }
          @if (auth.isAuthenticated()) {
            <button class="logout-btn" (click)="logout()">Log Out</button>
          }
        </div>
      </div>
    </nav>
    @if (error()) { <p class="error-banner">{{ error() }}</p> }
  `,
  styles: [`
    nav {
      background-color: var(--primary);
      color: white;
      box-shadow: var(--shadow-md);
    }
    .nav-inner {
      max-width: 1100px;
      margin: 0 auto;
      padding: 0 1rem;
      min-height: 64px;
      flex-wrap: wrap;
      gap: 12px;
      padding-block: 10px;
      box-sizing: border-box;
      display: flex;
      align-items: center;
      justify-content: space-between;
    }
    .brand-group {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .brand {
      font-weight: 700;
      font-size: 1.25rem;
      letter-spacing: 0.05em;
    }
    .role-badge {
      font-size: 0.7rem;
      font-weight: 600;
      background-color: rgba(255, 255, 255, 0.15);
      padding: 0.2rem 0.6rem;
      border-radius: 4px;
      color: #ecf0f1;
    }
    .links {
      display: flex;
      align-items: center;
      gap: 1rem;
      flex-wrap: wrap;
    }
    .links a {
      color: #bdc3c7;
      text-decoration: none;
      font-weight: 500;
      font-size: 0.95rem;
      transition: color 0.2s;
    }
    .links a:hover, .links a.active {
      color: white;
    }
    .logout-btn {
      background-color: transparent;
      border: 1px solid rgba(255,255,255,0.3);
      padding: 0.4rem 1rem;
      font-size: 0.9rem;
    }
    .logout-btn:hover {
      background-color: rgba(255,255,255,0.1);
    }
  `]
})
export class NavBarComponent {
  auth = inject(AuthService);
  error = signal('');
  logout() {
    this.error.set('');
    this.auth.logout().subscribe({ error: () => this.error.set('Could not log out. Please try again.') });
  }
}
import { Component, inject } from '@angular/core';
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
          <span class="role-badge">{{ auth.currentUser()?.role ?? 'VISITOR' }}</span>
        </div>

        <div class="links">
          <a routerLink="/browse" routerLinkActive="active">Browse Hikes</a>
          
          @if (!auth.isAuthenticated()) {
            <a routerLink="/login" routerLinkActive="active">Log In</a>
          }
          
          @if (auth.isAuthenticated()) {
            <a routerLink="/me/signups" routerLinkActive="active">My Sign-ups</a>
            <a routerLink="/me/profile" routerLinkActive="active">My Profile</a>
          }
          
          @if (auth.currentUser()?.role === 'ORGANIZER' || auth.currentUser()?.role === 'ADMIN') {
            <a routerLink="/organizer/create" routerLinkActive="active">Create Hike</a>
          }

          @if (auth.isAuthenticated()) {
            <button class="logout-btn" (click)="auth.logout().subscribe()">Log Out</button>
          }
        </div>
      </div>
    </nav>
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
      height: 64px;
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
      gap: 1.5rem;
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
}
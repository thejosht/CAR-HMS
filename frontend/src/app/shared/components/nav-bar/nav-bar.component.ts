import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../../core/auth.service';

@Component({
  selector: 'app-nav-bar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  template: `
    <nav class="nav">
      <span class="brand">CAR-HMS</span>
      <span class="role-badge">{{ auth.currentUser()?.role ?? 'VISITOR' }}</span>
      <a routerLink="/browse" routerLinkActive="active">Browse Hikes</a>
      @if (!auth.isAuthenticated()) {
        <a routerLink="/login" routerLinkActive="active">Log In</a>
      }
      @if (auth.isAuthenticated()) {
        <button (click)="auth.logout().subscribe()">Log Out</button>
      }
    </nav>
  `
})
export class NavBarComponent {
  auth = inject(AuthService);
}
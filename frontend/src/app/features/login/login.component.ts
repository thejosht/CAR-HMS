import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule, RouterLink],
  template: `
    <h2>Log In</h2>
    <form class="panel form-grid" #form="ngForm" (ngSubmit)="submit()">
      <label>Email <input [(ngModel)]="email" name="email" type="email" required></label>
      <label>Password <input [(ngModel)]="password" name="password" type="password" required></label>
      <button type="submit" [disabled]="busy() || form.invalid">Log In</button>
    </form>
    <p>New member? <a routerLink="/register">Register with an invitation code</a>.</p>
    @if (error()) { <div class="error-banner">{{ error() }}</div> }
  `
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  email = ''; password = '';
  busy = signal(false); error = signal<string | null>(null);

  submit() {
    this.busy.set(true); this.error.set(null);
    this.auth.login(this.email, this.password).subscribe({
      next: () => { this.busy.set(false); this.router.navigate(['/browse']); },
      error: e => { this.busy.set(false); this.error.set(e?.error?.message ?? 'Login failed'); }
    });
  }
}

import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule],
  template: `
    <h2>Log In</h2>
    <form (ngSubmit)="submit()">
      <label>Email <input [(ngModel)]="email" name="email" type="email" required></label>
      <label>Password <input [(ngModel)]="password" name="password" type="password" required></label>
      <button type="submit" [disabled]="busy()">Log In</button>
    </form>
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
    this.auth.fetchCsrf().subscribe({
      next: () => this.doLogin(),
      error: () => this.doLogin()
    });
  }

  private doLogin() {
    this.auth.login(this.email, this.password).subscribe({
      next: u => {
        this.busy.set(false);
        this.router.navigate([u.role === 'ADMIN' ? '/browse' : '/browse']);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(e?.error?.message ?? 'Login failed');
      }
    });
  }
}
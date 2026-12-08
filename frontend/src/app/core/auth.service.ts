import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { catchError, of, tap } from 'rxjs';
import { API, CurrentUser } from './api-contract';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);

  currentUser = signal<CurrentUser | null>(null);
  isAuthenticated = () => this.currentUser() !== null;

  bootstrap() {
    return this.http.get<CurrentUser>(API.me).pipe(
      tap({ next: u => this.currentUser.set(u), error: () => this.currentUser.set(null) }),
      catchError(() => of(null))
    );
  }

  fetchCsrf() {
    return this.http.get(API.csrf, { withCredentials: true });
  }

  login(email: string, password: string) {
    return this.http.post<CurrentUser>(API.login, { email, password },
      { withCredentials: true }).pipe(tap(u => this.currentUser.set(u)));
  }

  logout() {
    return this.http.post(API.logout, {}, { withCredentials: true }).pipe(
      tap(() => {
        this.currentUser.set(null);
        this.router.navigate(['/browse']);
      })
    );
  }
}
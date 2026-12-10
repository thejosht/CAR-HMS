import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { catchError, map, of, switchMap, tap } from 'rxjs';
import { API, Role, SessionUser } from './api-contract';
import { ApiService } from './api.service';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private api = inject(ApiService);
  private router = inject(Router);

  currentUser = signal<SessionUser | null>(null);
  isAuthenticated = () => this.currentUser() !== null;
  hasRole = (role: Role) => this.currentUser()?.roles.includes(role) ?? false;

  bootstrap() {
    return this.http.get<SessionUser>(API.me).pipe(
      catchError(() => of(null)),
      tap(user => this.currentUser.set(user))
    );
  }

  login(email: string, password: string) {
    return this.api.post<SessionUser>(API.login, { email, password }).pipe(
      tap(user => this.currentUser.set(user)),
      switchMap(user => this.api.csrf().pipe(map(() => user)))
    );
  }

  logout() {
    return this.api.post<void>(API.logout).pipe(
      tap(() => {
        this.currentUser.set(null);
        this.router.navigate(['/browse']);
      }),
      switchMap(() => this.api.csrf())
    );
  }
}

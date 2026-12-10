import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';
import { SessionUser } from './api-contract';

describe('CAR-HMS API', () => {
  let api: ApiService;
  let auth: AuthService;
  let http: HttpTestingController;
  const organizer: SessionUser = {
    userId: 'user', hikerId: 'hiker', name: 'Organizer', email: 'organizer@example.test',
    roles: ['HIKER', 'ORGANIZER']
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    api = TestBed.inject(ApiService);
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('refreshes CSRF before and after login and keeps all roles', () => {
    auth.login(organizer.email, 'password').subscribe(user => expect(user).toEqual(organizer));
    http.expectOne('/api/auth/csrf').flush(null, { status: 204, statusText: 'No Content' });
    const login = http.expectOne('/api/auth/login');
    expect(login.request.method).toBe('POST');
    expect(login.request.body).toEqual({ email: organizer.email, password: 'password' });
    login.flush(organizer);
    http.expectOne('/api/auth/csrf').flush(null, { status: 204, statusText: 'No Content' });
    expect(auth.hasRole('ORGANIZER')).toBe(true);
    expect(auth.hasRole('HIKER')).toBe(true);
  });

  it('treats a missing session as a signed-out visitor', () => {
    auth.bootstrap().subscribe(user => expect(user).toBeNull());
    http.expectOne('/api/auth/me').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('uses the API filter names', () => {
    api.hikes({ trail: 'Trail', date: '2026-12-12', difficulty: 'DIFFICULT', includeFull: true }).subscribe();
    const request = http.expectOne(r => r.url === '/api/hikes');
    expect(request.request.params.get('trailName')).toBe('Trail');
    expect(request.request.params.get('date')).toBe('2026-12-12');
    expect(request.request.params.get('difficulty')).toBe('DIFFICULT');
    expect(request.request.params.get('includeFull')).toBe('true');
    request.flush([]);
  });

  it('requests CSRF before registering for a hike', () => {
    api.signup('hike-id').subscribe();
    http.expectOne('/api/auth/csrf').flush(null, { status: 204, statusText: 'No Content' });
    const request = http.expectOne('/api/hikes/hike-id/registrations');
    expect(request.request.method).toBe('POST');
    request.flush({ registrationId: 'reg-id', status: 'CONFIRMED' });
  });
});

import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { App } from './app';
import { AuthService } from './core/auth.service';

describe('App', () => {
  beforeEach(() => TestBed.configureTestingModule({
    imports: [App],
    providers: [provideRouter([]), provideHttpClient()]
  }));

  it('shows public navigation for a visitor', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const nav = fixture.nativeElement.querySelector('nav').textContent;
    expect(nav).toContain('CAR-HMS');
    expect(nav).toContain('Register');
    expect(nav).not.toContain('Manage Hikes');
    expect(nav).not.toContain('Trails');
  });

  it('shows organizer and hiker navigation for an organizer', () => {
    TestBed.inject(AuthService).currentUser.set({
      userId: 'user', hikerId: 'hiker', name: 'Organizer', email: 'organizer@example.test',
      roles: ['HIKER', 'ORGANIZER']
    });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const nav = fixture.nativeElement.querySelector('nav').textContent;
    expect(nav).toContain('Create Hike');
    expect(nav).toContain('My Sign-ups');
    expect(nav).toContain('Trails');
    expect(nav).not.toContain('Members');
  });

  it('shows trails for hikers without organizer or administrator actions', () => {
    TestBed.inject(AuthService).currentUser.set({
      userId: 'user', hikerId: 'hiker', name: 'Hiker', email: 'hiker@example.test', roles: ['HIKER']
    });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const nav = fixture.nativeElement.querySelector('nav').textContent;
    expect(nav).toContain('Trails');
    expect(nav).not.toContain('Manage Hikes');
    expect(nav).not.toContain('Members');
  });

  it('shows administration without hiker-only links for an admin', () => {
    TestBed.inject(AuthService).currentUser.set({
      userId: 'admin', hikerId: null, name: 'Admin', email: 'admin@example.test', roles: ['ADMIN']
    });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const nav = fixture.nativeElement.querySelector('nav').textContent;
    expect(nav).toContain('Members');
    expect(nav).toContain('Trails');
    expect(nav).toContain('Reports');
    expect(nav).not.toContain('My Profile');
    expect(nav).not.toContain('Create Hike');
  });
});

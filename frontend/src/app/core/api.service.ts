import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { switchMap } from 'rxjs';
import {
  API, AdminHiker, CertificationInput, CloseSummary, CreateHikeInput, DemoTimeInput,
  HikeView, HikerProfile, MembershipStatus, ProfileInput, RegisterHikerInput,
  RegistrationView, ReminderSummary, TrailUsageInput, TrailUsageView, TrailView
} from './api-contract';

@Injectable({ providedIn: 'root' })
export class ApiService {
  private http = inject(HttpClient);

  csrf() {
    return this.http.get<void>(API.csrf);
  }

  post<T>(path: string, body: unknown = {}) {
    return this.csrf().pipe(switchMap(() => this.http.post<T>(path, body)));
  }

  put<T>(path: string, body: unknown) {
    return this.csrf().pipe(switchMap(() => this.http.put<T>(path, body)));
  }

  register(input: RegisterHikerInput) {
    return this.post<{ hikerId: string }>(API.hikers, input);
  }

  profile() { return this.http.get<HikerProfile>(API.profile); }
  updateProfile(input: ProfileInput) { return this.put<HikerProfile>(API.profile, input); }

  hikes(filters: { trail?: string; date?: string; difficulty?: string; includeFull?: boolean } = {}) {
    let params = new HttpParams();
    if (filters.trail) params = params.set('trailName', filters.trail);
    if (filters.date) params = params.set('date', filters.date);
    if (filters.difficulty) params = params.set('difficulty', filters.difficulty);
    if (filters.includeFull) params = params.set('includeFull', 'true');
    return this.http.get<HikeView[]>(API.hikes, { params });
  }

  signup(id: string) { return this.post<RegistrationView>(`${API.hikes}/${id}/registrations`); }
  registrations() { return this.http.get<RegistrationView[]>(API.registrations); }
  cancelSignup(id: string) { return this.post<void>(`/api/registrations/${id}/cancel`); }
  trails() { return this.http.get<TrailView[]>(API.trails); }
  managedHikes() { return this.http.get<HikeView[]>(API.manageHikes); }
  createHike(input: CreateHikeInput) { return this.post<HikeView>(API.hikes, input); }
  cancelHike(id: string, reason: string) {
    return this.post<void>(`${API.hikes}/${id}/cancel`, { reason });
  }

  adminHikers() { return this.http.get<AdminHiker[]>(API.adminHikers); }
  membership(id: string, membershipStatus: MembershipStatus) {
    return this.put<void>(`${API.adminHikers}/${id}/membership`, { membershipStatus });
  }
  certify(id: string, input: CertificationInput) {
    return this.post<void>(`${API.adminHikers}/${id}/certifications`, input);
  }
  trailUsage(input: TrailUsageInput) { return this.post<TrailUsageView>(API.trailUsage, input); }
  closeHikes(input: DemoTimeInput) { return this.post<CloseSummary>(API.closeHikes, input); }
  reminders(input: DemoTimeInput) { return this.post<ReminderSummary>(API.reminders, input); }
}

export function errorMessage(error: any): string {
  return error?.error?.message ?? 'Could not complete the request. Please try again.';
}

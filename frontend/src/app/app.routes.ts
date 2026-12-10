import { Routes } from '@angular/router';
import { roleGuard } from './core/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'browse' },
  { path: 'browse', loadComponent: () => import('./features/browse-hikes/browse-hikes.component').then(m => m.BrowseHikesComponent) },
  { path: 'hikes/:id', loadComponent: () => import('./features/hike-details/hike-details.component').then(m => m.HikeDetailsComponent) },
  { path: 'login', loadComponent: () => import('./features/login/login.component').then(m => m.LoginComponent) },
  { path: 'trails', canActivate: [roleGuard(['HIKER', 'ORGANIZER', 'ADMIN'])], loadComponent: () => import('./features/trails/trails.component').then(m => m.TrailsComponent) },
  { path: 'register', data: { register: true }, loadComponent: () => import('./features/account/account.component').then(m => m.AccountComponent) },
  { path: 'me/profile', canActivate: [roleGuard(['HIKER'])], loadComponent: () => import('./features/account/account.component').then(m => m.AccountComponent) },
  { path: 'me/signups', canActivate: [roleGuard(['HIKER'])], loadComponent: () => import('./features/registrations/registrations.component').then(m => m.RegistrationsComponent) },
  { path: 'organizer/create', canActivate: [roleGuard(['ORGANIZER'])], loadComponent: () => import('./features/organizer/create-hike.component').then(m => m.CreateHikeComponent) },
  { path: 'organizer/hikes', canActivate: [roleGuard(['ORGANIZER', 'ADMIN'])], loadComponent: () => import('./features/organizer/manage-hikes.component').then(m => m.ManageHikesComponent) },
  { path: 'admin/hikers', canActivate: [roleGuard(['ADMIN'])], loadComponent: () => import('./features/admin/members.component').then(m => m.MembersComponent) },
  { path: 'admin/reports', canActivate: [roleGuard(['ADMIN'])], loadComponent: () => import('./features/admin/reports.component').then(m => m.ReportsComponent) },
  { path: 'admin/demo', canActivate: [roleGuard(['ADMIN'])], loadComponent: () => import('./features/admin/scheduled-tasks.component').then(m => m.ScheduledTasksComponent) },
  { path: '**', redirectTo: 'browse' }
];

import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'browse' },
  {
    path: 'browse',
    loadComponent: () =>
      import('./features/browse-hikes/browse-hikes.component').then(m => m.BrowseHikesComponent)
  },
  {
    path: 'hikes/:id',
    loadComponent: () =>
      import('./features/hike-details/hike-details.component').then(m => m.HikeDetailsComponent)
  },
  {
    path: 'login',
    loadComponent: () =>
      import('./features/login/login.component').then(m => m.LoginComponent)
  },
  { path: '**', redirectTo: 'browse' }
];
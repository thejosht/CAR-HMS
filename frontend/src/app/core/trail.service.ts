import { Injectable } from '@angular/core';
import { ApiService } from './api.service';

@Injectable({ providedIn: 'root' })
export class TrailService {
  constructor(private api: ApiService) {}

  getTrails() {
    return this.api.trails();
  }
}

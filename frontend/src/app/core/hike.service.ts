import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { API, HikeDetails, HikeSummary } from './api-contract';
import { HikeService } from './hike.service.token';

@Injectable()
export class HttpHikeService implements HikeService {
  private http = inject(HttpClient);

  search(f: { trail?: string; date?: string; difficulty?: string }) {
    let p = new HttpParams();
    if (f.trail) p = p.set('trail', f.trail);
    if (f.date) p = p.set('date', f.date);
    if (f.difficulty) p = p.set('difficulty', f.difficulty);
    return this.http.get<HikeSummary[]>(API.hikes, { params: p });
  }

  get(id: string) {
    return this.http.get<HikeDetails>(API.hike(id));
  }
}
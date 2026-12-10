import { Injectable, inject } from '@angular/core';
import { map } from 'rxjs';
import { ApiService } from './api.service';
import { HikeService } from './hike.service.token';

@Injectable()
export class HttpHikeService implements HikeService {
  private api = inject(ApiService);

  search(filters: { trail?: string; date?: string; difficulty?: string; includeFull?: boolean }) {
    return this.api.hikes(filters);
  }

  get(id: string) {
    return this.api.hikes({ includeFull: true }).pipe(
      map(hikes => hikes.find(hike => hike.hikeId === id) ?? null)
    );
  }
}

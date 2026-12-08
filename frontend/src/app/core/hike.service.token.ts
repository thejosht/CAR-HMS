import { InjectionToken } from '@angular/core';
import { Observable } from 'rxjs';
import { HikeDetails, HikeSummary } from './api-contract';

export interface HikeService {
  search(filters: { trail?: string; date?: string; difficulty?: string }): Observable<HikeSummary[]>;
  get(id: string): Observable<HikeDetails>;
}

export const HIKE_SERVICE = new InjectionToken<HikeService>('HIKE_SERVICE');
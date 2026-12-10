import { InjectionToken } from '@angular/core';
import { Observable } from 'rxjs';
import { HikeView } from './api-contract';

export interface HikeService {
  search(filters: { trail?: string; date?: string; difficulty?: string; includeFull?: boolean }): Observable<HikeView[]>;
  get(id: string): Observable<HikeView | null>;
}

export const HIKE_SERVICE = new InjectionToken<HikeService>('HIKE_SERVICE');

import { Injectable } from '@angular/core';
import { Observable, of, delay } from 'rxjs';
import { HikeDetails, HikeSummary } from './api-contract';
import { HikeService } from './hike.service.token';

const HIKES: HikeDetails[] = [
  {
    id: '1', title: 'Sunrise Ridge Walk', trailName: 'Blue Mountain Trail',
    date: '2026-12-20', startTime: '08:00', difficulty: 'EASY',
    organizerName: 'Alex Morgan', placesLeft: 8, status: 'OPEN',
    duration: '3 hours', maxParticipants: 12, deadline: '2026-12-18T18:00',
    meetingPoint: 'North car park, beside the visitor centre',
    description: 'A gentle sunrise loop with moderate elevation.'
  },
  {
    id: '2', title: 'Fern Valley Circuit', trailName: 'Fern Valley Trail',
    date: '2026-12-24', startTime: '08:00', difficulty: 'MODERATE',
    organizerName: 'Alex Morgan', placesLeft: 2, status: 'OPEN',
    duration: '4 hours', maxParticipants: 12, deadline: '2026-12-22T18:00',
    meetingPoint: 'North car park, beside the visitor centre',
    description: 'Forest circuit with a few steep sections.'
  },
];

@Injectable()
export class MockHikeService implements HikeService {
  search(): Observable<HikeSummary[]> { return of(HIKES).pipe(delay(200)); }
  get(id: string): Observable<HikeDetails> {
    return of(HIKES.find(h => h.id === id)!).pipe(delay(200));
  }
}
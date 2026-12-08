export const API = {
  csrf:   '/api/auth/csrf',
  login:  '/api/auth/login',
  me:     '/api/auth/me',
  logout: '/api/auth/logout',
  hikes:  '/api/hikes',
  hike:   (id: string) => `/api/hikes/${id}`,
  signUp: (id: string) => `/api/hikes/${id}/signups`,
} as const;

export type Role = 'HIKER' | 'ORGANIZER' | 'ADMIN';

export interface CurrentUser {
  id: string;
  role: Role;
  hikerId: string | null;
  displayName: string;
}

export interface HikeSummary {
  id: string;
  title: string;
  trailName: string;
  date: string;
  startTime: string;
  difficulty: 'EASY' | 'MODERATE' | 'HARD';
  organizerName: string;
  placesLeft: number;
}

export interface HikeDetails extends HikeSummary {
  status: 'OPEN' | 'FULL' | 'CLOSED' | 'CANCELLED' | 'FINISHED';
  duration: string;
  maxParticipants: number;
  deadline: string;
  meetingPoint: string;
  description: string;
}

export interface ApiError { code: string; message: string; }
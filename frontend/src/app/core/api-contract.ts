export const API = {
  csrf: '/api/auth/csrf',
  login: '/api/auth/login',
  me: '/api/auth/me',
  logout: '/api/auth/logout',
  hikes: '/api/hikes',
  trails: '/api/trails',
  profile: '/api/me/profile',
  hikers: '/api/hikers',
  registrations: '/api/me/registrations',
  manageHikes: '/api/hikes/manage',
  adminHikers: '/api/admin/hikers',
  trailUsage: '/api/admin/reports/trail-usage',
  closeHikes: '/api/admin/demo/close-hikes',
  reminders: '/api/admin/demo/send-reminders'
} as const;

export type Role = 'HIKER' | 'ORGANIZER' | 'ADMIN';
export type SkillLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED' | 'EXPERT';
export type Difficulty = 'EASY' | 'MODERATE' | 'DIFFICULT' | 'VERY_DIFFICULT';
export type MembershipStatus = 'ACTIVE' | 'EXPIRED' | 'SUSPENDED';
export type HikeStatus = 'OPEN' | 'FULL' | 'CLOSED' | 'CANCELLED' | 'FINISHED';
export type RegistrationStatus = 'CONFIRMED' | 'WAITLISTED' | 'CANCELLED';

export interface LoginInput {
  email: string;
  password: string;
}

export interface SessionUser {
  userId: string;
  hikerId: string | null;
  name: string;
  email: string;
  roles: Role[];
}

export interface ProfileInput {
  name: string;
  email: string;
  phone: string;
  address: string;
  dateOfBirth: string;
  emergencyContactName: string;
  emergencyContactPhone: string;
  skillLevel: SkillLevel;
}

export interface RegisterHikerInput extends ProfileInput {
  invitationCode: string;
  password: string;
  waiverAccepted: boolean;
  legalGuardianName?: string | null;
}

export interface CertificationInput {
  certificateNumber: string;
  issuedOn: string;
  expiresOn: string;
  organizerLevel: Difficulty;
}

export interface HikerProfile extends ProfileInput {
  hikerId: string;
  membershipStatus: MembershipStatus;
  roles: Role[];
  certifications: CertificationInput[];
  waiverAccepted: boolean;
  legalGuardianName: string | null;
}

export interface AdminHiker {
  hikerId: string;
  name: string;
  email: string;
  membershipStatus: MembershipStatus;
  roles: Role[];
  certifications: CertificationInput[];
}

export interface MembershipInput {
  membershipStatus: MembershipStatus;
}

export interface TrailView {
  trailId: string;
  name: string;
  difficulty: Difficulty;
  meetingPoint: string;
  hikingPermitted: boolean;
  opensOn: string;
  closesOn: string;
}

export interface CreateHikeInput {
  title: string;
  description: string;
  trailId: string;
  startsAt: string;
  expectedDurationMinutes: number;
  registrationDeadline: string;
  capacity: number;
}

export interface HikeView extends CreateHikeInput {
  hikeId: string;
  trailName: string;
  difficulty: Difficulty;
  meetingPoint: string;
  organizerId: string;
  organizerName: string;
  status: HikeStatus;
  remainingPlaces: number;
  matchesHikerSkill: boolean | null;
  canRegister: boolean;
  canCancel: boolean;
}

export interface RegistrationView {
  registrationId: string;
  hikeId: string;
  hikeTitle: string;
  trailName: string;
  meetingPoint: string;
  startsAt: string;
  registrationDeadline: string;
  hikeStatus: HikeStatus;
  status: RegistrationStatus;
  registeredAt: string;
  waitlistPosition: number | null;
  canCancel: boolean;
}

export interface CancelHikeInput {
  reason: string;
}

export interface TrailUsageInput {
  trailId: string;
  from: string;
  to: string;
}

export interface TrailUsageView extends TrailUsageInput {
  reportId: string;
  trailName: string;
  hikeCount: number;
  participantCount: number;
  cancelledHikeCount: number;
}

export interface DemoTimeInput {
  now?: string;
}

export interface CloseSummary {
  closedHikeIds: string[];
}

export interface ReminderSummary {
  sent: number;
  queued: number;
}

export interface ApiError {
  code: string;
  message: string;
}

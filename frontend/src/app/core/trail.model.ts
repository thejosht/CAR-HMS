export interface Trail {
  id: string;
  name: string;
  difficulty: string;
  meetingPoint: string;
  hikingPermitted: boolean;
  opensOn: string;
  closesOn: string;
  latitude?: number;
  longitude?: number;
}
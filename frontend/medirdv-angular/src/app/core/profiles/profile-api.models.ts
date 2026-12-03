export interface SpecialtyRef {
  specialtyId: string;
  name: string;
}

export interface DoctorSummary {
  doctorId: string;
  displayName: string;
  bio?: string;
  specialties: SpecialtyRef[];
  timezone?: string;
}

export interface DoctorProfile extends DoctorSummary {
  phone?: string;
}

export interface DoctorProfileInput {
  displayName: string;
  bio?: string;
  phone?: string;
  specialtyIds?: string[];
  timezone?: string;
}

export interface DoctorSearchPage {
  items: DoctorSummary[];
  page: number;
  size: number;
  totalItems: number;
}

export interface DoctorSearchQuery {
  specialtyId?: string;
  q?: string;
  page: number;
  size: number;
}

export interface PatientProfile {
  patientId: string;
  firstName: string;
  lastName: string;
  phone?: string;
  insuranceNumber?: string;
}

export interface PatientProfileInput {
  firstName: string;
  lastName: string;
  phone?: string;
  insuranceNumber?: string;
}

export type PatientProfilePatch = Partial<PatientProfileInput>;

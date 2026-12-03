export type AppointmentStatus = 'PENDING_CONFIRMATION' | 'CONFIRMED' | 'DECLINED' | 'CANCELLED_BY_PATIENT' | 'CANCELLED_BY_DOCTOR' | 'COMPLETED';

export const APPOINTMENT_STATUS_LABELS: Record<AppointmentStatus, string> = {
  PENDING_CONFIRMATION: 'En attente de confirmation', CONFIRMED: 'Confirmé', DECLINED: 'Refusé',
  CANCELLED_BY_PATIENT: 'Annulé par le patient', CANCELLED_BY_DOCTOR: 'Annulé par le médecin', COMPLETED: 'Terminé'
};

export interface BookingRequest {
  doctorId: string;
  slotId: string;
  eligibilityCheckId?: string;
  withoutInsurance?: true;
  slotStartAt?: string;
  proceedDespiteOutcome?: boolean;
}

export interface Appointment {
  appointmentId: string;
  patientId: string;
  doctorId: string;
  slotId: string;
  startAt: string;
  status: AppointmentStatus;
  requestedAt: string;
  eligibilityCheckId?: string | null;
  proceedDespiteOutcome?: boolean | null;
  confirmedAt?: string | null;
  completedAt?: string | null;
  cancelledAt?: string | null;
  cancellationReason?: string | null;
}

export interface AppointmentPage {
  items: Appointment[];
  page: number;
  size: number;
  totalItems: number;
}

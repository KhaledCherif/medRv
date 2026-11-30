export type RegistrationRole = 'PATIENT' | 'DOCTOR';

export interface RegisterRequest {
  email: string;
  initialRole: RegistrationRole;
}

export interface AcceptedMessage {
  message: string;
}

export interface MagicLinkRequest {
  email: string;
}

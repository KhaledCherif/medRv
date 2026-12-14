import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { DoctorSearchComponent } from './features/doctors/doctor-search/doctor-search.component';
import { DoctorProfileComponent } from './features/doctors/doctor-profile/doctor-profile.component';
import { RegistrationComponent } from './features/auth/registration/registration.component';
import { MagicLinkLoginComponent } from './features/auth/magic-link-login/magic-link-login.component';
import { MagicLinkCallbackComponent } from './features/auth/magic-link-callback/magic-link-callback.component';
import { PatientDashboardComponent } from './features/patients/patient-dashboard/patient-dashboard.component';
import { EligibilityComponent } from './features/appointments/eligibility/eligibility.component';
import { BookingReviewComponent } from './features/appointments/booking-review/booking-review.component';
import { PatientAppointmentsComponent } from './features/appointments/patient-appointments/patient-appointments.component';
import { AppointmentDetailComponent } from './features/appointments/appointment-detail/appointment-detail.component';
import { EmailVerificationComponent } from './features/auth/email-verification/email-verification.component';
import { PatientProfileComponent } from './features/patients/patient-profile/patient-profile.component';
import { DoctorDashboardComponent } from './features/doctors/doctor-dashboard/doctor-dashboard.component';
import { DoctorEditorComponent } from './features/doctors/doctor-editor/doctor-editor.component';
import { DoctorScheduleComponent } from './features/doctors/doctor-schedule/doctor-schedule.component';
import { DoctorRequestsComponent } from './features/appointments/doctor-requests/doctor-requests.component';
import { DoctorAppointmentDetailComponent } from './features/appointments/doctor-appointment-detail/doctor-appointment-detail.component';
import { MfaSettingsComponent } from './features/auth/mfa-settings/mfa-settings.component';
import { NotificationsComponent } from './features/notifications/notifications/notifications.component';
import { DoctorAppointmentsComponent } from './features/appointments/doctor-appointments/doctor-appointments.component';
import { HomeComponent } from './features/home/home.component';
import { redirectSignedInGuard } from './core/auth/redirect-signed-in.guard';

const title = (page: string): string => `${page} · MediRDV`;

const routes: Routes = [
  { path: '', pathMatch: 'full', component: HomeComponent, canActivate: [redirectSignedInGuard], title: 'Prenez rendez-vous avec un médecin · MediRDV' },
  { path: 'doctors', component: DoctorSearchComponent, title: title('Trouver un médecin') },
  { path: 'doctors/:doctorId', component: DoctorProfileComponent, title: title('Profil du médecin') },
  { path: 'register', component: RegistrationComponent, title: title('Créer un compte') },
  { path: 'login', component: MagicLinkLoginComponent, title: title('Connexion') },
  { path: 'auth/verify-email', component: EmailVerificationComponent, title: title('Vérification de l’adresse e-mail') },
  { path: 'auth/magic-link', component: MagicLinkCallbackComponent, title: title('Connexion en cours') },
  { path: 'patient', component: PatientDashboardComponent, title: title('Espace patient') },
  { path: 'patient/profile', component: PatientProfileComponent, title: title('Mon profil') },
  { path: 'patient/appointments', component: PatientAppointmentsComponent, title: title('Mes rendez-vous') },
  { path: 'patient/appointments/:appointmentId', component: AppointmentDetailComponent, title: title('Détail du rendez-vous') },
  { path: 'account/security', component: MfaSettingsComponent, title: title('Sécurité du compte') },
  { path: 'notifications', component: NotificationsComponent, title: title('Notifications') },
  { path: 'doctor/appointments', component: DoctorAppointmentsComponent, title: title('Mes rendez-vous') },
  { path: 'doctor', component: DoctorDashboardComponent, title: title('Espace médecin') },
  { path: 'doctor/profile', component: DoctorEditorComponent, title: title('Mon profil professionnel') },
  { path: 'doctor/schedule', component: DoctorScheduleComponent, title: title('Mes disponibilités') },
  { path: 'doctor/requests', component: DoctorRequestsComponent, title: title('Demandes de rendez-vous') },
  { path: 'doctor/appointments/:appointmentId', component: DoctorAppointmentDetailComponent, title: title('Détail du rendez-vous') },
  { path: 'booking/eligibility', component: EligibilityComponent, title: title('Vérification de la couverture') },
  { path: 'booking/review', component: BookingReviewComponent, title: title('Votre demande de rendez-vous') }
];

@NgModule({
  // New pages open at the top; footer links reach home sections from any page, offset past the sticky header.
  imports: [RouterModule.forRoot(routes, { scrollPositionRestoration: 'enabled', anchorScrolling: 'enabled', scrollOffset: [0, 88] })],
  exports: [RouterModule]
})
export class AppRoutingModule { }

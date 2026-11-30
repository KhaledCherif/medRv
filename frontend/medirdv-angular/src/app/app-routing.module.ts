import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { DoctorSearchComponent } from './features/doctor-search/doctor-search.component';
import { DoctorProfileComponent } from './features/doctor-profile/doctor-profile.component';

const routes: Routes = [{ path: 'doctors', component: DoctorSearchComponent }, { path: 'doctors/:doctorId', component: DoctorProfileComponent }];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule]
})
export class AppRoutingModule { }

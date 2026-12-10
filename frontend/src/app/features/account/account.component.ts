import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { HikerProfile, RegisterHikerInput, SkillLevel } from '../../core/api-contract';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { RequestState } from '../../core/request-state';
import { switchMap, tap } from 'rxjs';

@Component({
  imports: [FormsModule],
  template: `
    <h2>{{ register ? 'Register' : 'My Profile' }}</h2>
    @if (state.error()) { <p class="error-banner">{{ state.error() }}</p> }
    @if (state.notice()) { <p class="success-banner">{{ state.notice() }}</p> }
    @if (register || profile()) {
      @if (profile(); as p) {
        <section class="panel">
          <p><strong>Membership:</strong> {{ p.membershipStatus }}</p>
          <p><strong>Roles:</strong> {{ p.roles.join(', ') }}</p>
          @for (certificate of p.certifications; track certificate.certificateNumber) {
            <p>Certification {{ certificate.certificateNumber }} · {{ certificate.organizerLevel }}
              · Expires {{ certificate.expiresOn }}</p>
          }
        </section>
      }
      <form class="panel form-grid" #form="ngForm" (ngSubmit)="save()">
        @if (register) {
          <label>Invitation code <input name="invitationCode" [(ngModel)]="input.invitationCode" required></label>
        }
        <label>Full name <input name="name" [(ngModel)]="input.name" required></label>
        <label>Email <input name="email" type="email" [(ngModel)]="input.email" required email></label>
        @if (register) {
          <label>Password <input name="password" type="password" [(ngModel)]="input.password" required minlength="8"></label>
        }
        <label>Phone <input name="phone" type="tel" [(ngModel)]="input.phone" required></label>
        <label>Address <input name="address" [(ngModel)]="input.address" required></label>
        <label>Date of birth <input name="dateOfBirth" type="date" [(ngModel)]="input.dateOfBirth" required></label>
        <label>Emergency contact <input name="emergencyContactName" [(ngModel)]="input.emergencyContactName" required></label>
        <label>Emergency contact phone <input name="emergencyContactPhone" type="tel" [(ngModel)]="input.emergencyContactPhone" required></label>
        <label>Skill level
          <select name="skillLevel" [(ngModel)]="input.skillLevel">
            @for (level of skills; track level) { <option [value]="level">{{ level }}</option> }
          </select>
        </label>
        @if (register) {
          <label>Legal guardian name (required for minors)
            <input name="legalGuardianName" [(ngModel)]="input.legalGuardianName">
          </label>
          <label class="checkbox">
            <input name="waiverAccepted" type="checkbox" [(ngModel)]="input.waiverAccepted" required>
            I accept the waiver, or as legal guardian consent on behalf of the minor.
          </label>
        }
        <div class="actions">
          <button type="submit" [disabled]="state.busy() || form.invalid">{{ register ? 'Register' : 'Save profile' }}</button>
        </div>
      </form>
    } @else if (state.busy()) { <p>Loading profile…</p> }
  `
})
export class AccountComponent implements OnInit {
  private api = inject(ApiService);
  private auth = inject(AuthService);
  private router = inject(Router);
  register = inject(ActivatedRoute).snapshot.data['register'] === true;
  state = new RequestState();
  profile = signal<HikerProfile | null>(null);
  skills: SkillLevel[] = ['BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'];
  input: RegisterHikerInput = {
    name: '', email: '', phone: '', address: '', dateOfBirth: '',
    emergencyContactName: '', emergencyContactPhone: '', skillLevel: 'BEGINNER',
    invitationCode: '', password: '', waiverAccepted: false, legalGuardianName: ''
  };

  ngOnInit() {
    if (!this.register) this.state.run(this.api.profile(), profile => this.load(profile));
  }

  private load(profile: HikerProfile) {
    this.profile.set(profile);
    this.input = { ...this.input, ...profile };
  }

  save() {
    const { invitationCode, password, waiverAccepted, legalGuardianName,
      name, email, phone, address, dateOfBirth, emergencyContactName, emergencyContactPhone, skillLevel } = this.input;
    const personal = { name, email, phone, address, dateOfBirth, emergencyContactName, emergencyContactPhone, skillLevel };
    if (this.register) {
      this.state.run(this.api.register({
        ...personal, invitationCode, password, waiverAccepted, legalGuardianName: legalGuardianName || null
      }), () => this.router.navigate(['/login']));
    } else {
      this.state.run(this.api.updateProfile(personal).pipe(
        tap(profile => this.load(profile)),
        switchMap(() => this.auth.bootstrap())
      ), () => {}, 'Profile saved.');
    }
  }
}

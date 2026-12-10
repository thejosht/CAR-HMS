import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AdminHiker, CertificationInput, Difficulty, MembershipStatus } from '../../core/api-contract';
import { ApiService } from '../../core/api.service';
import { RequestState } from '../../core/request-state';
import { switchMap } from 'rxjs';

@Component({
  imports: [FormsModule],
  template: `
    <h2>Members</h2>
    @if (state.error()) { <p class="error-banner">{{ state.error() }}</p> }
    @if (state.notice()) { <p class="success-banner">{{ state.notice() }}</p> }
    @for (hiker of hikers(); track hiker.hikerId) {
      <article class="panel">
        <h3>{{ hiker.name }} <span class="badge status">{{ hiker.membershipStatus }}</span></h3>
        <p>{{ hiker.email }} · {{ hiker.roles.join(', ') }}</p>
        <form class="inline-form" (ngSubmit)="saveMembership(hiker.hikerId)">
          <label>Membership
            <select name="membership" [(ngModel)]="memberships[hiker.hikerId]">
              @for (status of statuses; track status) { <option [value]="status">{{ status }}</option> }
            </select>
          </label>
          <button type="submit" [disabled]="state.busy()">Update membership</button>
        </form>
        @for (certificate of hiker.certifications; track certificate.certificateNumber) {
          <p>Certificate {{ certificate.certificateNumber }} · {{ certificate.organizerLevel }} · Expires {{ certificate.expiresOn }}</p>
        }
        @if (selected() === hiker.hikerId) {
          <form class="form-grid" #form="ngForm" (ngSubmit)="saveCertificate(hiker.hikerId)">
            <label>Certificate number <input name="certificateNumber" [(ngModel)]="certificate.certificateNumber" required></label>
            <label>Issue date <input type="date" name="issuedOn" [(ngModel)]="certificate.issuedOn" required></label>
            <label>Expiry date <input type="date" name="expiresOn" [(ngModel)]="certificate.expiresOn" required></label>
            <label>Organizer level
              <select name="organizerLevel" [(ngModel)]="certificate.organizerLevel">
                @for (level of levels; track level) { <option [value]="level">{{ level }}</option> }
              </select>
            </label>
            <div class="actions">
              <button type="submit" [disabled]="state.busy() || form.invalid">Save certification</button>
              <button type="button" class="btn-outline" (click)="selected.set(null)">Cancel</button>
            </div>
          </form>
        } @else {
          <button class="btn-outline" [disabled]="state.busy()" (click)="editCertificate(hiker.hikerId)">Record certification</button>
        }
      </article>
    } @empty {
      @if (!state.busy() && !state.error()) { <p>No members found.</p> }
    }
  `
})
export class MembersComponent implements OnInit {
  private api = inject(ApiService);
  state = new RequestState();
  hikers = signal<AdminHiker[]>([]);
  memberships: Record<string, MembershipStatus> = {};
  statuses: MembershipStatus[] = ['ACTIVE', 'EXPIRED', 'SUSPENDED'];
  levels: Difficulty[] = ['EASY', 'MODERATE', 'DIFFICULT', 'VERY_DIFFICULT'];
  selected = signal<string | null>(null);
  certificate: CertificationInput = this.emptyCertificate();

  private emptyCertificate(): CertificationInput {
    return { certificateNumber: '', issuedOn: '', expiresOn: '', organizerLevel: 'EASY' };
  }
  private load(rows: AdminHiker[]) {
    this.memberships = Object.fromEntries(rows.map(h => [h.hikerId, h.membershipStatus]));
    this.hikers.set(rows);
  }
  ngOnInit() { this.state.run(this.api.adminHikers(), rows => this.load(rows)); }
  editCertificate(id: string) { this.certificate = this.emptyCertificate(); this.selected.set(id); }
  saveMembership(id: string) {
    this.state.run(this.api.membership(id, this.memberships[id]).pipe(switchMap(() => this.api.adminHikers())),
      rows => this.load(rows), 'Membership updated.');
  }
  saveCertificate(id: string) {
    this.state.run(this.api.certify(id, this.certificate).pipe(switchMap(() => this.api.adminHikers())),
      rows => { this.load(rows); this.selected.set(null); }, 'Certification recorded.');
  }
}

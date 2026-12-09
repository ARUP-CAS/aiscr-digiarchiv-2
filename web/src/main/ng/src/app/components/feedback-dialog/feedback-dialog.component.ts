
import { Component, Inject, OnDestroy, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogRef, MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TranslateModule } from '@ngx-translate/core';
import { AppConfiguration } from '../../app-configuration';
import { AppService } from '../../app.service';
import { AppState } from '../../app.state';
import { MatFormFieldModule } from '@angular/material/form-field';
//import { ReCaptchaV3Service } from 'ng-recaptcha-2';
import { MatInputModule } from '@angular/material/input';
import { firstValueFrom, timeout } from 'rxjs';
import { RecaptchaService } from '../../shared/recaptcha.service';

@Component({
  imports: [
    TranslateModule,
    MatDialogModule,
    FormsModule,
    MatFormFieldModule,
    MatInputModule,
    MatIconModule,
    MatButtonModule,
    MatTooltipModule
  ],
  selector: 'app-feedback-dialog',
  templateUrl: './feedback-dialog.component.html',
  styleUrls: ['./feedback-dialog.component.scss'],
})
export class FeedbackDialogComponent implements OnInit, OnDestroy {

  name: string;
  mail: string;
  text: string;
  ident_cely: string;
  readonly submitting = signal(false);

  private destroyed = false;


  captchaToken = signal<string | null>(null);
  canSend = signal<boolean>(false);

  constructor(
    public dialogRef: MatDialogRef<FeedbackDialogComponent>,
    @Inject(MAT_DIALOG_DATA) public data: string,
    private state: AppState,
    public config: AppConfiguration,
    private service: AppService,
    //private recaptchaV3Service: ReCaptchaV3Service,
    private recaptchaService: RecaptchaService
  ) { }

  ngOnInit(): void {
    this.ident_cely = this.data;
    if (this.state.logged) {
      this.name = this.state.user.jmeno + ' ' + this.state.user.prijmeni;
      this.mail = this.state.user.email;
    }
    this.verifyCaptcha();
  }

  async verifyCaptcha(): Promise<void> {
    this.captchaToken.set(null);
    try {
      const token = await this.recaptchaService.getToken('myAction');
      if (token && token !== this.recaptchaService.token) {
        this.recaptchaService.token = token;
      }
      this.captchaToken.set(this.recaptchaService.token);
      this.service.verifyRecaptcha(this.captchaToken()).subscribe(res => {
        this.canSend.set(res.valid);
      });
    } catch (error) {
      console.error('reCAPTCHA failed:', error);
    }
  }
  

  // ngOnInit(): void {
  //   this.ident_cely = this.data;
  //   if (this.state.logged) {
  //     this.name = this.state.user.jmeno + ' ' + this.state.user.prijmeni;
  //     this.mail = this.state.user.email;
  //   }
  // }

  ngOnDestroy(): void {
    this.destroyed = true;
  }

  sendFeedback(): void {
    const token = this.captchaToken();
    if (!token) return;


    this.service.feedback(this.name, this.mail, this.text, this.ident_cely).subscribe(res => {
      if (res.hasError) {
        alert(this.service.getTranslation('dialog.alert.feedback_failed') + ': ' + res.error);
      } else {
        alert(this.service.getTranslation('dialog.alert.feedback_success'));
        this.dialogRef.close();
      }
    });
  }

  // async sendFeedback(): Promise<void> {
  //   if (this.submitting() || this.destroyed) return;
  //   this.submitting.set(true);

  //   try {
  //     const token = await firstValueFrom(this.recaptchaV3Service.execute('myAction').pipe(timeout(15000)));
  //     if (this.destroyed) return;
  //     if (!token) throw new Error('reCAPTCHA returned no token');

  //     const verification = await firstValueFrom(this.service.verifyRecaptcha(token)) as { valid: boolean };
  //     if (this.destroyed) return;
  //     if (!verification.valid) {
  //       alert(this.service.getTranslation('dialog.alert.feedback_failed'));
  //       return;
  //     }

  //     const res = await firstValueFrom() as { hasError: boolean; error?: string };
  //     if (this.destroyed) return;
  //     if (res.hasError) {
  //       alert(this.service.getTranslation('dialog.alert.feedback_failed') + ': ' + res.error);
  //     } else {
  //       alert(this.service.getTranslation('dialog.alert.feedback_success'));
  //       this.dialogRef.close();
  //     }
  //   } catch (err) {
  //     if (!this.destroyed) {
  //       alert(this.service.getTranslation('dialog.alert.feedback_failed') + ': ' + err);
  //     }
  //   } finally {
  //     this.submitting.set(false);
  //   }
  // }

  hasError() {
    // do it
    return false
  }

}

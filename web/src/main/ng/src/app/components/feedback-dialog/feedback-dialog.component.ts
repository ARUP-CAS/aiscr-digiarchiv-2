
import { Component, Inject, OnInit, signal } from '@angular/core';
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
import { MatInputModule } from '@angular/material/input';
import { RecaptchaService } from '../../shared/recaptcha.service';
import { firstValueFrom } from 'rxjs';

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
export class FeedbackDialogComponent implements OnInit {

  name: string;
  mail: string;
  text: string;
  ident_cely: string;
  readonly submitting = signal(false);
  
  captchaToken = signal<string | null>(null);
  canSend = signal<boolean>(false);
  recaptchaTokenError = signal<boolean>(false);
  sending = signal<boolean>(false);

  constructor(
    public dialogRef: MatDialogRef<FeedbackDialogComponent>,
    @Inject(MAT_DIALOG_DATA) public data: string,
    public state: AppState,
    public config: AppConfiguration,
    private service: AppService,
    private recaptchaService: RecaptchaService
  ) { }

  ngOnInit(): void {
    this.ident_cely = this.data;
    if (this.state.logged) {
      this.name = this.state.user.jmeno + ' ' + this.state.user.prijmeni;
      this.mail = this.state.user.email;
    }
    // this.verifyCaptcha();
  }

  async verifyCaptcha(): Promise<void> {
    this.captchaToken.set(null);
    this.canSend.set(false);
    try {
      const token = await this.recaptchaService.getToken('myAction');
      if (token && token !== this.recaptchaService.token) {
        this.recaptchaService.token = token;
      }
      this.captchaToken.set(this.recaptchaService.token);
      this.recaptchaTokenError.set(!this.captchaToken());
    } catch (error) {
      console.error('reCAPTCHA failed:', error);
      this.recaptchaTokenError.set(true);
      //return false;
    }
  }

  async resetCaptcha(): Promise<boolean> {
    try {
      const token = await this.recaptchaService.reset();
      return true;
    } catch (error) {
      console.error('reCAPTCHA failed:', error);
      return false;
    }
  }

  async sendFeedback(): Promise<void> {

    if (this.sending()) {
      return;
    }
    this.sending.set(true);
    await this.verifyCaptcha();
    if (this.recaptchaTokenError()) {
      this.sending.set(false);
      return;
    }

    this.service.feedback(this.name, this.mail, this.text, this.ident_cely, this.captchaToken()).subscribe(
      {
        next: (res) => {
          this.sending.set(false);
          if (res.hasError) {
            alert(this.service.getTranslation('dialog.alert.feedback_failed') + '. ' + this.service.getTranslation('dialog.alert.'+res.error));
          } else {
            alert(this.service.getTranslation('dialog.alert.feedback_success'));
            this.dialogRef.close();
          }
        },
        error: (err) => {
          this.sending.set(false);
          if (err.status === 429) {
            alert(this.service.getTranslation('dialog.alert.feedback_failed') + '. ' + this.service.getTranslationParams('dialog.alert.'+ err.error.error , {sec: err.error.sec}));
          } else {
            alert(this.service.getTranslation('dialog.alert.feedback_failed') + '. ' + this.service.getTranslation('dialog.alert.error_' + err.status));
          }
          
        },
      }
  );
  }

}

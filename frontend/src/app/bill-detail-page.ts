import { Component, DestroyRef, OnDestroy, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Subscription, finalize } from 'rxjs';
import { BillDetail } from './bill-query';
import { BillQueriesApi } from './bill-queries-api';
import { SessionContext } from './session-context';
import { displayAmount } from './transaction';
import { retryMessage } from './retry-message';
import { BillsApi } from './bills-api';
import { billDate } from './bill';

@Component({selector:'cp-bill-detail',imports:[RouterLink,FormsModule],templateUrl:'./bill-detail-page.html',styleUrl:'./bill-detail-page.css'})
export class BillDetailPage implements OnDestroy {
  private readonly api=inject(BillQueriesApi);
  private readonly writes=inject(BillsApi);
  private readonly context=inject(SessionContext);
  private readonly route=inject(ActivatedRoute);
  private readonly destroy=inject(DestroyRef);
  private readonly account=this.context.session();
  private readonly revision=this.context.revision;
  private request?: Subscription;
  private receiptRequest?: Subscription;
  private id='';
  readonly permitted=computed(()=>this.context.required && this.account !== null
    && this.context.matches(this.account) && this.context.revision===this.revision);
  readonly bill=signal<BillDetail|null>(null);
  readonly loading=signal(false);
  readonly error=signal('');
  readonly notFound=signal(false);
  receiptDate='';
  confirmed=false;
  readonly saving=signal(false);
  readonly pendingDate=signal<string|null>(null);
  readonly registrationError=signal('');
  readonly needsCheck=signal(false);
  readonly registered=signal(false);
  readonly dateInvalid=signal(false);
  readonly confirmationInvalid=signal(false);
  readonly labels={ABERTA:'Em aberto',VENCIDA:'Vencida',PAGA:'Paga'};
  readonly displayAmount=displayAmount;

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroy)).subscribe(params=>{
      const nextId=params.get('id') ?? '';
      if (nextId!==this.id) this.resetReceipt();
      this.id=nextId;
      this.load();
    });
  }

  load(): void {
    if (!this.permitted() || this.saving()) return;
    this.request?.unsubscribe();
    this.bill.set(null);
    this.error.set(''); this.notFound.set(false);
    this.registrationError.set('');
    this.registered.set(false);
    this.loading.set(true);
    this.request=this.api.get(this.id,this.account).pipe(finalize(()=>this.loading.set(false))).subscribe({
      next:bill=>{
        this.bill.set(bill);
        this.needsCheck.set(false);
        if (bill.recebimento) this.pendingDate.set(null);
      },
      error:error=>{
        this.notFound.set(error.status===404);
        this.error.set(retryMessage(error,'consultar a cobrança')
          ?? (error.status===404 ? 'Cobrança não encontrada.' : 'Não foi possível consultar a cobrança. Tente novamente.'));
      }
    });
  }

  register(): void {
    const bill=this.bill();
    if (!this.permitted() || !bill || bill.recebimento || this.saving() || this.loading() || this.needsCheck()) return;
    this.registrationError.set('');
    this.dateInvalid.set(false);
    this.confirmationInvalid.set(false);
    let selected: string;
    try { selected=this.pendingDate() ?? billDate(this.receiptDate); }
    catch {
      this.dateInvalid.set(true);
      this.registrationError.set('Informe uma data de recebimento válida.');
      return;
    }
    if (!this.confirmed) {
      this.confirmationInvalid.set(true);
      this.registrationError.set('Confirme o recebimento do valor integral.');
      return;
    }
    this.pendingDate.set(selected);
    this.saving.set(true);
    this.receiptRequest=this.writes.registerReceipt(bill,selected,this.account)
      .pipe(finalize(()=>this.saving.set(false))).subscribe({
        next:current=>{
          this.bill.set(current);
          this.pendingDate.set(null);
          this.registered.set(true);
        },
        error:error=>this.receiptFailure(error)
      });
  }

  private receiptFailure(error: {status?: number}): void {
    if (error.status===400 || error.status===422) {
      this.pendingDate.set(null);
      this.confirmed=false;
      this.dateInvalid.set(true);
      this.registrationError.set(error.status===422
        ? 'A data de recebimento não pode ser futura. Confira a data e tente novamente.'
        : 'Confira a data de recebimento e tente novamente.');
    } else if (error.status===409) {
      this.needsCheck.set(true);
      this.registrationError.set('Já existe um recebimento com outra data. Confira o registro da cobrança.');
    } else {
      this.registrationError.set(retryMessage(error,'registrar o recebimento')
        ?? 'Não foi possível confirmar o recebimento. Confira a cobrança ou tente novamente com a mesma data.');
    }
  }

  private resetReceipt(): void {
    this.receiptRequest?.unsubscribe();
    this.receiptDate='';
    this.confirmed=false;
    this.pendingDate.set(null);
    this.registrationError.set('');
    this.needsCheck.set(false);
    this.registered.set(false);
    this.dateInvalid.set(false);
    this.confirmationInvalid.set(false);
  }

  registeredAt(value: string): string {
    return new Intl.DateTimeFormat('pt-BR',{dateStyle:'short',timeStyle:'short',timeZone:'America/Sao_Paulo'})
      .format(new Date(value));
  }

  ngOnDestroy(): void { this.request?.unsubscribe(); this.receiptRequest?.unsubscribe(); }
}

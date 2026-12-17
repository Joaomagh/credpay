import { Component, DestroyRef, OnDestroy, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Subscription, finalize } from 'rxjs';
import { BillDetail, BillStatus } from './bill-query';
import { BillQueriesApi } from './bill-queries-api';
import { SessionContext } from './session-context';
import { displayAmount } from './transaction';
import { retryMessage } from './retry-message';
import { BillsApi } from './bills-api';
import { billDate } from './bill';
import { Icon } from './icon';
import { billReminder } from './bill-reminder';
import { copyText } from './copy-text';

@Component({selector:'cp-bill-detail',imports:[RouterLink,FormsModule,Icon],templateUrl:'./bill-detail-page.html',styleUrl:'./bill-detail-page.css'})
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
  private cancelRequest?: Subscription;
  private editRequest?: Subscription;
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
  readonly editing=signal(false);
  readonly editSaving=signal(false);
  readonly editError=signal('');
  readonly editNeedsCheck=signal(false);
  readonly editedNow=signal(false);
  /** Mensagem pronta para o cliente; o CredPay não envia, a pessoa copia e manda pelo canal dela. */
  readonly reminder=computed(()=>{ const bill=this.bill(); return bill ? billReminder(bill) : ''; });
  readonly reminderCopied=signal(false);
  readonly reminderCopyFailed=signal(false);
  editDescription='';
  editAmount='';
  editDue='';
  readonly confirmingCancel=signal(false);
  readonly cancelling=signal(false);
  readonly cancelError=signal('');
  readonly cancelNeedsCheck=signal(false);
  readonly cancelledNow=signal(false);
  readonly labels: Record<BillStatus,string>={ABERTA:'Em aberto',VENCIDA:'Vencida',PAGA:'Paga',CANCELADA:'Cancelada'};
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
    if (!this.permitted() || this.saving() || this.cancelling() || this.editSaving()) return;
    this.request?.unsubscribe();
    this.bill.set(null);
    this.error.set(''); this.notFound.set(false);
    this.registrationError.set('');
    this.registered.set(false);
    this.reminderCopied.set(false); this.reminderCopyFailed.set(false);
    this.resetCancel();
    this.resetEdit();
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

  startEdit(): void {
    const bill=this.bill();
    if (!bill || bill.recebimento || bill.cancelamento || this.saving() || this.cancelling()) return;
    this.editDescription=bill.descricao;
    this.editAmount=displayAmount(bill.valor);
    this.editDue=bill.vencimento;
    this.editError.set('');
    this.editedNow.set(false);
    this.editing.set(true);
  }

  discardEdit(): void { if (!this.editSaving()) { this.editing.set(false); this.editError.set(''); } }

  saveEdit(): void {
    const bill=this.bill();
    if (!this.permitted() || !bill || !this.editing() || this.editSaving() || this.editNeedsCheck()) return;
    this.editError.set('');
    this.editSaving.set(true);
    this.editRequest=this.writes.update(bill,{descricao:this.editDescription,valor:this.editAmount,vencimento:this.editDue},
      this.account).pipe(finalize(()=>this.editSaving.set(false))).subscribe({
      next:current=>{
        this.bill.set(current);
        this.editing.set(false);
        this.editedNow.set(true);
      },
      error:error=>{
        if (error.status===409) {
          this.editNeedsCheck.set(true);
          this.editError.set('Esta cobrança foi recebida ou cancelada. Confira o registro.');
        } else if (error.status===422 || error.status===400) {
          this.editError.set('Confira a descrição, o valor e o vencimento e tente novamente.');
        } else if (error.status===undefined && error instanceof Error) {
          this.editError.set(error.message);
        } else {
          this.editError.set(retryMessage(error,'salvar a alteração')
            ?? 'Não foi possível confirmar a alteração. Confira a cobrança ou tente novamente.');
        }
      }
    });
  }

  private resetEdit(): void {
    this.editRequest?.unsubscribe();
    this.editing.set(false);
    this.editError.set('');
    this.editNeedsCheck.set(false);
    this.editedNow.set(false);
  }

  askCancel(): void { if (!this.saving() && !this.cancelling()) this.confirmingCancel.set(true); }

  keepBill(): void { if (!this.cancelling()) this.confirmingCancel.set(false); }

  cancel(): void {
    const bill=this.bill();
    if (!this.permitted() || !bill || bill.recebimento || bill.cancelamento || this.cancelling() || this.saving()
        || this.loading() || this.cancelNeedsCheck()) return;
    this.cancelError.set('');
    this.cancelling.set(true);
    this.cancelRequest=this.writes.cancel(bill,this.account).pipe(finalize(()=>this.cancelling.set(false))).subscribe({
      next:current=>{
        this.bill.set(current);
        this.confirmingCancel.set(false);
        this.cancelledNow.set(true);
      },
      error:error=>{
        if (error.status===409) {
          this.cancelNeedsCheck.set(true);
          this.cancelError.set('Esta cobrança já foi recebida. Confira o registro.');
        } else {
          this.cancelError.set(retryMessage(error,'cancelar a cobrança')
            ?? 'Não foi possível confirmar o cancelamento. Confira a cobrança ou tente novamente.');
        }
      }
    });
  }

  private resetCancel(): void {
    this.cancelRequest?.unsubscribe();
    this.confirmingCancel.set(false);
    this.cancelError.set('');
    this.cancelNeedsCheck.set(false);
    this.cancelledNow.set(false);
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

  async copyReminder(value: string, field: HTMLTextAreaElement): Promise<void> {
    this.reminderCopied.set(false);
    this.reminderCopyFailed.set(false);
    if (await copyText(value, field)) this.reminderCopied.set(true);
    else this.reminderCopyFailed.set(true);
  }

  registeredAt(value: string): string {
    return new Intl.DateTimeFormat('pt-BR',{dateStyle:'short',timeStyle:'short',timeZone:'America/Sao_Paulo'})
      .format(new Date(value));
  }

  ngOnDestroy(): void { this.request?.unsubscribe(); this.receiptRequest?.unsubscribe(); this.cancelRequest?.unsubscribe(); this.editRequest?.unsubscribe(); }
}

import { Component, DestroyRef, OnDestroy, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subscription, finalize } from 'rxjs';
import { BillDetail } from './bill-query';
import { BillQueriesApi } from './bill-queries-api';
import { SessionContext } from './session-context';
import { displayAmount } from './transaction';
import { retryMessage } from './retry-message';

@Component({selector:'cp-bill-detail',imports:[RouterLink],templateUrl:'./bill-detail-page.html',styleUrl:'./bill-detail-page.css'})
export class BillDetailPage implements OnDestroy {
  private readonly api=inject(BillQueriesApi);
  private readonly context=inject(SessionContext);
  private readonly route=inject(ActivatedRoute);
  private readonly destroy=inject(DestroyRef);
  private readonly account=this.context.session();
  private readonly revision=this.context.revision;
  private request?: Subscription;
  private id='';
  readonly permitted=computed(()=>this.context.required && this.account !== null
    && this.context.matches(this.account) && this.context.revision===this.revision);
  readonly bill=signal<BillDetail|null>(null);
  readonly loading=signal(false);
  readonly error=signal('');
  readonly labels={ABERTA:'Em aberto',VENCIDA:'Vencida',PAGA:'Paga'};
  readonly displayAmount=displayAmount;

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroy)).subscribe(params=>{
      this.id=params.get('id') ?? '';
      this.load();
    });
  }

  load(): void {
    if (!this.permitted()) return;
    this.request?.unsubscribe();
    this.bill.set(null);
    this.error.set('');
    this.loading.set(true);
    this.request=this.api.get(this.id,this.account).pipe(finalize(()=>this.loading.set(false))).subscribe({
      next:bill=>this.bill.set(bill),
      error:error=>this.error.set(retryMessage(error,'consultar a cobrança')
        ?? (error.status===404 ? 'Cobrança não encontrada.' : 'Não foi possível consultar a cobrança. Tente novamente.'))
    });
  }

  registeredAt(value: string): string {
    return new Intl.DateTimeFormat('pt-BR',{dateStyle:'short',timeStyle:'short',timeZone:'America/Sao_Paulo'})
      .format(new Date(value));
  }

  ngOnDestroy(): void { this.request?.unsubscribe(); }
}

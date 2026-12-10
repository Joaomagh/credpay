import type { FullResult, Reporter, TestCase, TestResult, TestStep } from '@playwright/test/reporter';

// Keep public CI output limited to static scenario/step names and aggregate counts.
// Only a fixed category of the error is printed, never its message, values or request data.
export function errorKind(message = ''): string {
  if (/Protocol error|No resource with given identifier|No data found for resource|body is unavailable/i.test(message)) {
    return 'browser-protocol';
  }
  if (/Timeout|timed out/i.test(message)) return 'timeout';
  if (/expect\(/.test(message)) return 'assertion';
  return 'other';
}
export default class SafeReporter implements Reporter {
  private passed = 0;
  private failed = 0;
  private skipped = 0;
  private errors = 0;
  constructor(private readonly options: {expected: number}) {}
  onTestEnd(test: TestCase, result: TestResult): void {
    if (result.status === 'passed') this.passed++;
    else if (result.status === 'skipped') this.skipped++;
    else this.failed++;
    console.log(`Browser: ${result.status} — ${test.parent.project()?.name} / ${test.title}`);
    for (const error of result.errors) {
      const source = error.stack?.match(/contas\.spec\.ts:(\d+):\d+/);
      if (source) console.log(`Browser: contas.spec.ts line ${source[1]}; kind=${errorKind(error.message)}; error values omitted.`);
    }
  }
  onStepEnd(_test: TestCase, _result: TestResult, step: TestStep): void {
    if (step.category === 'test.step' && step.error) console.log(`Browser: failed step — ${step.title}`);
    if (step.error && step.location) {
      console.log(`Browser: failed at line ${step.location.line}; request data omitted.`);
    }
  }
  onError(): void { this.errors++; console.log('Browser: runner error; no request data published.'); }
  async onEnd(result: FullResult): Promise<{status: 'passed' | 'failed'}> {
    console.log(`Browser: passed=${this.passed}, failed=${this.failed}, skipped=${this.skipped}, errors=${this.errors}`);
    return {status: result.status === 'passed' && this.passed === this.options.expected && this.failed === 0
      && this.skipped === 0 && this.errors === 0 ? 'passed' : 'failed'};
  }
}

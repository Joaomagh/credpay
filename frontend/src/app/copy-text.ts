/**
 * Copia pela área de transferência; se o navegador negar ou não tiver a API, seleciona o campo e tenta o comando
 * de cópia do próprio navegador. Sem nenhum dos dois, o texto fica selecionado e a tela orienta usar Ctrl+C.
 */
export async function copyText(value: string, field: HTMLInputElement | HTMLTextAreaElement): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(value);
    return true;
  } catch {
    // Permissão negada ou API ausente: segue para a seleção do campo.
  }
  field.focus();
  field.select();
  return document.execCommand('copy');
}

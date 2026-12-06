# Melhorias básicas — depois do MVP

Lista curta de próximos passos simples. Nada aqui está implementado; cada item entra com teste próprio.

## Produto

- **Editar e excluir** cliente e cobrança ainda aberta (hoje só é possível criar).
- **Corrigir recebimento** registrado por engano, com motivo e histórico preservado.
- **Busca e ordenação** na lista de cobranças (por cliente, vencimento e valor).
- **Resumo no topo**: total em aberto, vencido e recebido no mês.
- **Exportar CSV** das cobranças da conta.
- **Recuperar senha e confirmar e-mail** por um serviço de envio de e-mail (hoje não existe; a tela avisa).

## Segurança e operação

- **Limite por IPv6 em blocos /64**, para que trocar de endereço dentro da mesma rede não renove o limite.
- **Limites em armazenamento compartilhado** (hoje ficam na memória de uma instância).
- **Alerta quando a API cair**: falha visível do workflow keep-awake ou monitor externo gratuito.
- **Logs estruturados com ID da requisição** entre o proxy e a API.
- **Expirar sessões em todos os dispositivos** quando a senha mudar (depende da troca de senha existir).

## Experiência

- **Estados vazios com exemplo** ("crie seu primeiro cliente") em todas as listas.
- **Máscara de valor em reais** no campo de cobrança.
- **Data de recebimento já preenchida com hoje**, **filtro da lista preservado na URL** e **indicação da conta conectada** no topo (achados do QA de 06/12).
- **Teste em celular real** da URL publicada a cada mudança visual.

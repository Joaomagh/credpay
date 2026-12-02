# Triagem de dependências e imagens

## Revalidação para fechamento — 02/12/2026

A candidata derivada PostgreSQL17.12/Alpine3.24 na PR256/head58175ed passou build/probe/scan46949258338 em AMD64/ARM64 com zero achados nas cinco severidades, artefatos conferidos por hash (spec§9.196). Isso não promove o banco. No inventário geral46949996173/head e7bb21f, apps/JARs e base UBI10 não têm achados; Bookworm ativo17.11 conserva CRITICAL4/HIGH136. Alpine oficial17.11 com gosu tem CRITICAL1/HIGH58 e é outro alvo, não a candidata corrigida.

RabbitMQ4.3.7/OTP27.3.4.19 agora registra HIGH7/CRITICAL0 nas duas arquiteturas: CVE-2026-140044 em BusyBox/binsh/ssl_client e CVE-2026-107494/124709 em libcrypto3/libssl3. Correção disponível no relatório não significa instalada; triagem/remediação e novos testes/scans são obrigatórios antes de publicação. Não há aceite residual ou supressão.

O audit integral do frontend bloqueou Sonar46949996265 por GHSA-37g9-w4hg-h9qr/CVE-2026-140009 em ws8.21.0 transitivo de ferramentas Workers. Baseline oficial da correção8.23.0 e override da mesma major em avaliação, com audit red local e regressões previstas em spec§9.197. Não usar downgrade forçado nem excluir dependências dev do audit. Os seis riscos históricos Sonar PR243 continuam com seus limites próprios.

## Candidata isolada em avaliação — 17/11/2026

A [PR #243](https://github.com/Joaomagh/credpay/pull/243) integrou o teste do proxy no runtime local Workers após7checks/gate verdes; o bot Sonar indicou6 novos riscos de dependência ainda não triados. Isso não altera o bloqueio da imagem PostgreSQL. Próximo experimento: [PostgreSQL17.12/Alpine3.24 derivado](postgres-candidate/README.md), com `su-exec`0.3-r0 substituindo o binário Go `gosu` no filesystem final. Base oficial fixada por digest; o CI nativo deve executar inicialização, escrita, reinício em volume próprio e scan completo. Até revisar resultados em AMD64/ARM64, a candidata não é baseline aprovada, não toca volumes Bookworm e não autoriza URL pública. Nenhum achado foi suprimido ou aceito.

Atualização da [PR #244, run 44026136151](https://github.com/Joaomagh/credpay/actions/runs/44026136151): o primeiro build herdou a camada antiga de `gosu` no TAR e foi corretamente recusado. O estágio final achatado passou a prova nativa de inicialização, UID, SQL e reinício em AMD64/ARM64. O Trivy0.75.0 identificou Alpine3.24.4, 46 pacotes no alvo OS e ambos os relatórios selecionados registraram UNKNOWN0/LOW0/MEDIUM0/HIGH0/CRITICAL0. Isso é o resultado da base de dados do scan desse run; ainda faltam revisão dos inventários por arquitetura, integração dos serviços, portabilidade/restauração com backup novo e decisão de promoção. A imagem ativa e os volumes Bookworm não mudaram.

## Inventário nativo da PR241 — 16/11/2026

O [run 43813561379](https://github.com/Joaomagh/credpay/actions/runs/43813561379) passou em AMD64 e ARM64, com Trivy0.75.0 e bases atualizadas. O resultado `lang-pkgs/gobinary` atribuiu o alvo a `usr/local/bin/gosu` **tanto na imagem PostgreSQL ativa quanto na candidata Alpine**. A identidade do binário está comprovada; alcance e exploração de cada CVE ainda exigem triagem por ID e versão. Contagens em cada arquitetura: Bookworm CRITICAL4/HIGH135/MEDIUM229/LOW176/UNKNOWN11; Alpine CRITICAL1/HIGH44/MEDIUM38/LOW3/UNKNOWN2; RabbitMQ CRITICAL0/HIGH0/MEDIUM1; base UBI10 e quatro alvos de aplicativos sem achados neste scan. Os números de 07/11 abaixo são históricos, com outra versão da base de vulnerabilidades. Nenhuma imagem foi promovida, achado suprimido ou risco aceito.

A [PR241](https://github.com/Joaomagh/credpay/pull/241) foi integrada em9856ac1 após cinco checks verdes no head4a9d65e. A [release oficial `gosu` 1.20](https://github.com/tianon/gosu/releases/tag/1.20), publicada em25/10, atualiza `moby/sys/user` para0.4.1, mas declara build em Go1.24.6; a Dockerfile [PostgreSQL Alpine oficial](https://github.com/docker-library/postgres/blob/master/Dockerfile-alpine.template) ainda usa `gosu`1.19 no recorte consultado. Portanto, substituir somente a versão `gosu` pela1.20 não demonstra correção dos achados de `stdlib` apontados pelo scanner. Os mantenedores recomendam análise de alcance com `govulncheck` na [política de segurança](https://github.com/tianon/gosu/security); isso ainda não foi executado no binário das imagens pinadas. Sem waiver ou mudança de imagem.

## Estado integrado — 07/11/2026 após PR239

Em16/11, o perfil público da PR240/f64ebb9 foi integrado após17checks verdes e gate96,3% no delta; não altera o inventário do banco nem autoriza deploy. A investigação seguinte selecionou apenas o caminho lógico `Target` dos resultados `gobinary` sem publicar configuração/segredos da imagem. O run da PR241 acima confirmou `gosu`; ambos os perfis PostgreSQL continuam bloqueados.

APT remediado por TemurinUBI10 na PR239/bfb7715 após16checks/gate95,2% do delta: Inventory42408782054 encontrou zero achados nos4alvos de apps emAMD64/ARM64, com versõesRPM/ausênciaAPT, fluxo/sessões e persistência/recuperação comprovados. ClienteAMQP corrigido naPR237. Isso não aprova toda a pilha: PostgreSQLBookwormC4/H75/M204/L171/U1, brokerM1/zlib e candidatoPostgreSQLAlpineC1/H25/M32/L3/U1 permanecem no mesmo inventário. A candidataAlpine não foi promovida; seusHIGH/CRITICAL são do resultadoGo/stdlib1.24.6, mas o caminho do binário ainda não foi atribuído no artefato selecionado. Sem conclusão de alcance ou supressão. Revisar antes da publicação; prepararHTTPS/sessão é independente e não remove esse bloqueio. Evidências/IDs/hashes emspec§9.169.

## Candidata PostgreSQL/Bookworm e base UBI10 — 07/11/2026

Resultado intermediário Inventory42408022831: Bookworm reconstruídoCRITICAL4/HIGH75 (antes16/99), UBI10base HIGH0/CRITICAL0/154pacotes, Java21.0.13/curl presente/APT ausente nas2arquiteturas. Os4críticos restantes: CVE-2025-7458/sqlite, CVE-2026-6653/libxml, CVE-2023-45853/zlib e CVE-2025-68121/Go1.24.6. Redução não é correção integral nem aceite. Apps passam à candidataUBI10 e exigem novos scans/fluxo/sessões/persistência antes de integrar. O inventário inclui agora uma candidata PostgreSQL17.11Alpine separada (digest3540c036), sem trocar banco ativo ou reutilizar volumesglibc no musl; portabilidade/restauração devem ser demonstradas antes de adoção. Baseline completa, hashes e TDD em spec§9.169. Os resultados anteriores abaixo são cortes históricos dessa avaliação.

PR238/dbf718f integrou o inventário ampliado após5checks e gate94,1% do delta;17testes Python e cenários de symlink executados sem skips no Linux. Os4S8707 do writer foram corrigidos sem classificação manual. O Inventory42406680634 repetiu CRITICAL16/HIGH99 no banco e HIGH18 na candidataUBI9. Achados completos/IDs/hashes em spec§9.168; a integração do controle não é aceite dessas imagens.

Reconstrução oficial PostgreSQL17.11/Bookworm em avaliação: índice665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994, metadata05Nov, AMD73bedc9e/ARM9da3effe. Mantém linha, distribuição e diretório de dados, com pins ativos alinhados em testes/Compose/kind. Ainda exige novos scans, suíte completa, persistência e recuperação. SQLite/libxml podem continuar sem fixBookworm; não declarar correção integral ou aceitar resíduos. Nenhum volume local alterado.

UBI9 recusada; avaliação seguinte usa Temurin21.0.13_9-jre-ubi10-minimal, índice6be4b394b6e718bcebce12a579576ea82f9a5bffed0e7bd7445ea1ba416c260a, metadata06Nov, AMD78f8ad06/ARM365beff2. Somente base candidata; aplicativos continuamNoble, HIGHAPT preservado. Scan, Java/curl/APT e compatibilidade precisam de prova antes de promover; nenhuma instalação/remoção própria de pacotes. Baselines e fontes completas em spec§9.169.

## Inventário ampliado e base alternativa — 07/11/2026

Cliente5.37.0/Netty4.2.18 integrado na PR237/9d2cd92, com16checks e gate93% do delta. Os3MEDIUMJava estão ausentes dos4alvos/2arquiteturas no Inventory42402648097; JARs sem achados nessa varredura. Imagens permanecem HIGH2/MEDIUM27/LOW4 pelo APT e demais pacotes OS. Composição e artefatos em spec§9.167; ausência nesse scan não comprova segurança universal.

Próximo inventário separado cobre PostgreSQL e RabbitMQ pinados e a base candidata Temurin21.0.13_9/UBI9. `infrastructure-baseline.json` registra fontes/OS/versões antes de pull. Coletar versões reais PostgreSQL/RabbitMQ/OTP/JRE sem rede nos containers de consulta, sob usuário não-root/capabilitiesdrop, e conferir imagem/arquitetura e pacotes do scanner. O relatório preserva todos os achados retornados e exclui Env. RabbitMQ, Erlang e JRE exigem também revisão vendor na versão observada; não presumir detecção completa pelo Trivy. A candidataUBI9 tem índicedfbc27ed/AMD82e1c8ac/ARM00e1fda1 e permanece só avaliação, sem trocar os apps ou instalar/remover pacotes. Scans/compatibilidade ainda pendentes; HIGHAPT continua bloqueando a baseline de produção.

Resultado inicial real Inventory42405230267, AMDjob128501375250/ARMjob128501375269: PostgreSQL17.11,148pacotes, CRITICAL16/HIGH99/MEDIUM245/LOW181/UNKNOWN8 em cada arquitetura. São7IDsCRITICAL em16ocorrências: CVE-2026-13221/42496/8376 repetidos nos4pacotesPerl, CVE-2025-7458/sqlite3, CVE-2026-6653/libxml2, CVE-2023-45853/zlib e CVE-2025-68121/stdlibGo. Fixed/status preservados nos artefatos; não presumir que todos sejam exploráveis pela API ou estejam corrigidos. Banco passa a bloqueador prioritário; avaliar primeiro reconstrução oficial na mesma linha17/Bookworm, com novo scan e provas de persistência. Não alterar volumes existentes ou trocar libc/locale silenciosamente.

RabbitMQ4.3.7/OTP27.3.4.19:30pacotes, HIGH0/CRITICAL0/MEDIUM1, CVE-2026-4738/zlib1.3.2-r1→1.4-r0. UBI9/JRE21.0.13:149pacotes, HIGH18/CRITICAL0/MEDIUM209/LOW190, curl presente/APT ausente; candidata recusada para promoção. AusênciaAPT não basta para aprová-la. Outra base oficial pode ser avaliada, preservando resultados e bloqueioNoble. Revisão vendor continua necessária para broker/OTP/JRE e condições dos achados.

Sonar da mesma PR bloqueou4gravações CLI porS8707; correção fixa entrada/saída e recusa escape/symlink/sobrescrita no workspace. Gate mantido; nova análise pendente, sem resolução manual dos IDs ou aceite de vulnerabilidade.

## Cliente AMQP — candidata de correção em07/11/2026

Proposta5.34.0→5.37.0, com Netty4.2.18.Final explícito para preservar a versão pedida no POM do cliente, acima do4.2.17 gerenciado pelo Boot. Metadata/checksums oficiais dos12JARs registrados antes da resolução em java-runtime-baseline.json. Mesmas linhas de componentes e Java21, sem novo framework. O verificador compara nomes/versões/hashes dentro dos dois JARs e recusa ausência, duplicação, downgrade, bytes divergentes ou membros adicionais dessas famílias. Não substitui o inventário completo.

Fontes vendor: [106121/JSONReader](https://github.com/rabbitmq/rabbitmq-java-client/security/advisories/GHSA-cqgh-8p3p-mx4m) informa5.37.0, enquanto o inventário anterior indicava5.36.1; divergência preservada. [106122/shortstr](https://github.com/rabbitmq/rabbitmq-java-client/security/advisories/GHSA-7822-rcf6-97fx) indica5.36.0 e [106123/URI em exceções](https://github.com/rabbitmq/rabbitmq-java-client/security/advisories/GHSA-h6w7-qmcm-q6xr) indica5.35.0. Teste sem rede com credenciais fictícias comprovou exposição na versão antiga e ausência no stack/causas da candidata. Aceite ainda exige suíte, mensageria/recuperação reais e scans nativos dos4alvos, sem ocultar novos achados. HIGHAPT permanece bloqueador independente.

## Broker RabbitMQ — candidata de correção em06/11/2026

Revisão das [fontes oficiais](https://www.rabbitmq.com/security) encontrou avisos que abrangem o pin4.3.5 atual. [GHSA-9h6g-46wc-m2f5/HIGH](https://github.com/rabbitmq/rabbitmq-server/security/advisories/GHSA-9h6g-46wc-m2f5) descreve consumo de memória por mensagem AMQP incompleta enviada por usuário autenticado; o limite de mensagem só era conferido ao completar o corpo. [GHSA-3wxh-g236-vm46/HIGH](https://github.com/rabbitmq/rabbitmq-server/security/advisories/GHSA-3wxh-g236-vm46) envolve amplificação de logs em falhas LDAP. Management/OAuth, STOMP/OAuth, conversão AMQP e redaction de credenciais têm avisos próprios na mesma lista. Não houve PoC ou ataque ao ambiente; plugins/condições não devem ser presumidos ativos, e rede interna não equivale a correção.

Candidata: patch oficial4.3.7-management-alpine na mesma linha4.3. Metadata consultada antes de qualquer pull: índice `sha256:eb338b3fc8f5c251028c0022ac0de3fe1db2d599d1c6a08b45898f756f248881`, atualizado06/11/14:53UTC; filhoamd64 `sha256:de0d0aadd78c3cb9cf94a6acf5651e170dc35d2130a66b3594504fb9e7be3373` e arm64 `sha256:728e54184d22a4116a9aa4a8ef2061544d96e5f443a02bd7847e95d2e247d712`. [Imagem oficial](https://hub.docker.com/_/rabbitmq). Vendor indica4.3.7 como correção dos avisos citados; comprovar versão executada, arquitetura, quorum, persistência e recuperação antes da integração. Não ampliar privilégios, alterar dados locais, suprimir achados ou tratar inventário dos aplicativos como scan do broker. Os quatro alvos do inventário atual não incluem essa imagem; cobertura de OS/Erlang/broker ainda precisa de recorte próprio. Publicação continua bloqueada por APT e aceites externos.

## Bloqueio atual de publicação — 06/11/2026

Inventory42279661421 da PR232 passou identidade/completude em AMD64 e ARM64 e detectou **CVE-2026-109518/HIGH** em `apt` e `libapt-pkg6.0t64`2.8.3 nas duas imagens. São duas ocorrências por imagem de um único CVE, repetidas entre serviços/arquiteturas. Cada JAR conserva HIGH0/CRITICAL0/MEDIUM3; imagens têm HIGH2/CRITICAL0/MEDIUM30/LOW4. Artefatos selecionados, hashes e limites em spec§9.163. Job verde não aceita esses achados nem libera deploy.

[Ubuntu](https://ubuntu.com/security/CVE-2026-109518), aviso de04/11 consultado06/11, informa correção Noble em2.8.4ubuntu0.1. A condição envolve um atacante no caminho HTTP de aquisição de pacotes APT, redirects e retries, podendo instalar pacote não verificado com privilégios de root. Não foi demonstrada exploração pelas rotas Java do CredPay; os aplicativos rodam UID10001. Isso não dispensa remediação ou disposição explícita, e nenhuma foi aceita.

Consulta à metadata oficial de `21.0.13_9-jre-noble` e `21-jre-noble` em06/11 ainda retornou o índice0eda5830, atualizado01/11, cuja execução contém2.8.3. Correção do pacote publicada não equivale a correção instalada. Próxima ação: localizar/revalidar imagem oficial corrigida, registrar baseline antes da adoção, executar smoke e os inventários das duas arquiteturas. Preservar os guards e o relatório bruto; não modificar pacotes manualmente, suprimir o ID ou declarar a v1 publicada enquanto o bloqueio permanecer. Outros achados seguem visíveis.

**Estado técnico de18/10, revalidado em22/10/2026:** PR178/ea175e1 integrou oito checks verdes no head7e4233d. Inventory122 conserva quatro alvos completos selecionados107pacotes/JAR243/imagem, HIGH0/CRITICAL0, MEDIUM3/JAR e MEDIUM32/LOW22/imagem; achados iguais ao Inventory111, sem supressão. Detalhes, identidade, DBs e limites em [V1_VALIDATION.md](../../docs/V1_VALIDATION.md). Este corte não substitui um inventário atualizado após a retomada22/10, não cobre infraestrutura externa e não fecha ensaio ou revisão histórica. A migração B08.6c e seus aceites posteriores substituem os estados preparatórios abaixo.

## Atualização de24/10 — inventário da PR187

Inventory/run40109185999, artefato12566116281, conserva os mesmos pacotes dos quatro alvos do corte22/10 e HIGH0/CRITICAL0. JARs permanecem com3MEDIUM; cada imagem passa de32 para33MEDIUM, conservando22LOW. Identidade, bases, hash, cobertura e limites em [V1_VALIDATION.md](../../docs/V1_VALIDATION.md). A correção de identidade HTTP não altera runtime nem resolve os achados abaixo.

- **CVE-2026-88648 / libgnutls30t64 3.8.3-1.1ubuntu3.6:** novo MEDIUM nas duas imagens, sem Fixed. [Ubuntu](https://ubuntu.com/security/CVE-2026-88648) informa gnutls28/Noble vulnerável com correção adiada; a descrição envolve validação X.509 e controle de uma CA subordinada. A nota registra contestação pelo upstream e ausência de correção, o que não equivale a dispensa ou prova de inaplicabilidade. A exposição concreta dos consumidores nativos nesta imagem ainda não foi estabelecida; preservar achado e acompanhar atualização oficial. Nenhum PoC executado, patch próprio ou disposição de risco aprovada.
- **CVE-2026-85091 / zlib1g 1:1.3.dfsg-3.1ubuntu2.2:** ID já presente, agora Fixed1:1.3.dfsg-3.1ubuntu2.3/Statusfixed. [Ubuntu](https://ubuntu.com/security/CVE-2026-85091) confirma essa correção para Noble. Instalado permanece2.2; Statusfixed indica disponibilidade, não remediação instalada. Preservar a severidade MEDIUM do inventário e as informações oficiais próprias, sem reclassificar o relatório. Avaliar atualização de imagem oficial junto das correções curl já documentadas, com baseline/testes/novo inventário antes de promover candidata. Não modificar pacotes manualmente na imagem ou alegar correção sem execução.

As fontes oficiais foram consultadas em24/10. Não há novos IDs nos JARs, mudança de pacote instalado ou exclusão de scanner. Manutenção de runtime e acompanhamento do achado sem correção permanecem explícitos; integração da correção HTTP não autoriza implantação externa ou aceita essas vulnerabilidades.

## Candidata de manutenção — 04/11/2026

Temurin `21.0.13_9-jre-noble` mantém a linha Java 21 e Ubuntu Noble. A imagem oficial informa índice `sha256:0eda5830ed7b669abc246a8dc520ea8a23cab06f9a8d4b6964109e2f2394e46f` e manifesto Linux/amd64 `sha256:db724162e4ff5f71fa0a2815026314d9e5e0e9a139f49be1d4717e6930e93341`. A candidata anterior de 25/10 trazia curl corrigido em seu SBOM, com zlib ainda em `1:1.3.dfsg-3.1ubuntu2.2`. [Registro oficial](https://hub.docker.com/layers/library/eclipse-temurin/21.0.13_9-jre-noble/images/sha256-db724162e4ff5f71fa0a2815026314d9e5e0e9a139f49be1d4717e6930e93341) · [Receita fixada](https://github.com/adoptium/containers/blob/a240a79c19afb3da535529e29ab3156d5c08a6e0/21/jre/ubuntu/noble/Dockerfile)

O smoke deve confirmar `curl` e `libcurl4t64` em `8.5.0-2ubuntu10.16`, `zlib1g` em `1:1.3.dfsg-3.1ubuntu2.3` e preservar as versões corrigidas de OpenSSL nos dois aplicativos. O inventário completo deve verificar a composição, os achados removidos e os novos achados antes da promoção. O achado de GnuTLS segue em triagem. [Aviso curl](https://ubuntu.com/security/notices/USN-8932-1) · [Aviso zlib](https://ubuntu.com/security/notices/USN-8954-1)

## Baseline proposta para a sessão de contas

O serviço de transações precisa de filtros servlet, autenticação por credenciais e sessão HTTP para a evolução com contas. A proposta é usar `spring-security-config` e `spring-security-web` alinhados pelo BOM de Spring Security em `7.0.8`, atualização de manutenção na mesma linha 7.0 gerenciada pelo Boot 4.0.8. O perfil experimental registra explicitamente a cadeia de filtros. A promoção exige revisar o inventário dos quatro alvos e testar o perfil de sessão e o fluxo local anterior. [Release oficial](https://spring.io/blog/2026/10/23/spring-security-maintenance-releases/) · [Gerenciamento de versões](https://docs.spring.io/spring-security/reference/7.0/getting-spring-security.html)

O primeiro recorte usa PBKDF2-HMAC-SHA256 com 600.000 iterações, salt por senha e armazenamento de hash no PostgreSQL. A decisão usa a implementação do Spring Security e a criptografia do JDK. Os testes usam dados fictícios. O perfil fica restrito à validação local de sessão até o aceite de autorização por dono e de controles de abuso. [OWASP Password Storage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)

## Histórico inicial — 2026-10-08

**Estado consolidado em 2026-10-09:** JDBC integrado na PR #127; Inventory #13 registra HIGH0/JAR1/imagem e CRITICAL2/alvo. Os três IDs restantes e a proposta de publicação estão no final deste documento. As tabelas e preparações anteriores preservam o histórico.

Fonte: [Inventory #2](https://github.com/Joaomagh/credpay/actions/runs/37843133113), head `e947fb7`, checkout de merge da PR `3ae9d97b82995a4e4cbc30a24996812a42df567b`. Os quatro relatórios passaram cobertura e identidade. Artefato selecionado: seis arquivos, SHA256 `a6f5ed68255b2a8e5e5f2758937ea6588390737a32f990ae8bfa5a9398fd7363`, retenção sete dias. Esta triagem parcial preserva o resultado; não aprova segurança ou define exceções.

| Alvo | Pacotes | LOW | MEDIUM | HIGH | CRITICAL |
|---|---:|---:|---:|---:|---:|
| transacoes-jar | 71 | 1 | 12 | 10 | 5 |
| transacoes-image | 214 | 22 | 27 | 11 | 5 |
| processamento-jar | 71 | 1 | 12 | 10 | 5 |
| processamento-image | 214 | 22 | 27 | 11 | 5 |

UNKNOWN=0 em todos os alvos. As contagens se repetem entre apps/JAR/imagem; não somar como CVEs únicos. Cada imagem contém 143 pacotes Ubuntu e 71 dependências Java reconhecidas.

## Prioridade do próximo incremento

| Componente instalado | Indicação de correção no scan | Próxima ação |
|---|---|---|
| Tomcat embed core 10.1.55 | 10.1.58, mantendo a linha 10.1 | Verificar os três CRITICAL e advisories Apache; escolher atualização compatível e repetir suítes/fluxo/scan |
| Jackson core/databind 2.21.4 | 2.21.7 na mesma linha | Verificar cinco HIGH e BOM coerente; parser HTTP recebe dados externos, não presumir ausência de exposição |
| RabbitMQ Java client 5.25.0 | 5.34.0 cobre versões indicadas nos quatro HIGH | Conferir advisories/compatibilidade com Spring AMQP e repetir testes reais de publicação/consumo |
| PostgreSQL JDBC 42.7.11 | 42.7.12 | Conferir advisory HIGH e repetir persistência/migrations/fluxo |
| libssl3 3.0.2-0ubuntu1.29 | 3.0.2-0ubuntu1.30 | Conferir Ubuntu e escolher runtime oficial atualizado por digest; não alterar pacotes manualmente no container |
| Spring MVC 6.2.19 | Scan indica 7.0.9 | Investigar condições e suporte antes de propor mudança de major; não misturar Framework 7 com Boot 3 |

Versões da tabela são indicações do scanner, não baseline já aprovada/resolvida. Verificar disponibilidade, advisories e BOM antes de baixar dependências novas. Uma atualização deve provar redução dos achados e preservar comportamento; não reduzir controles ou ocultar CVEs para produzir verde.

## Condições Spring já investigadas

[CVE-2026-47884](https://spring.io/security/cve-2026-47884/) depende de XsltView e renderização sem nome explícito sob mapeamento amplo. [CVE-2026-47890](https://spring.io/security/cve-2026-47890/) depende de SSE com fragmentos de views e dados controlados por atacante. Os advisories Spring classificam esses casos como MEDIUM/LOW; o inventário registra CRITICAL conforme sua base. Preservar ambas as informações, sem reclassificar o relatório bruto.

Busca em `transacoes-service/src/main` e `processamento-service/src/main` não encontrou XsltView, SseEmitter, ServerSentEvent, FragmentsRendering ou text/event-stream. O controller de transações usa REST/JSON. Isso sugere ausência das condições descritas no código atual, mas não é prova dinâmica, exceção aprovada ou ausência de outros riscos. A correção OSS indicada muda de major; a versão 6.2.20 aparece como suporte Enterprise nas fontes oficiais. Não contratar serviço nem migrar arquitetura automaticamente.

## Aceite de B08.6b

Revisar todos os HIGH/CRITICAL do inventário, vincular condições/fontes e uma ação por componente; definir baseline compatível antes da resolução, atualizar em incrementos pequenos e repetir scan e suítes afetadas. Política de bloqueio e eventuais exceções precisam de justificativa estreita, prazo e revisão. Este documento não cria ignorefile, supressão, aceite de risco ou certificação.

## Atualização Tomcat — B08.6b.1

[Inventory #5](https://github.com/Joaomagh/credpay/actions/runs/37844620033), head a7972fb, checkout0a746a28: CRITICAL5→2 por alvo, com71 pacotes/JAR e214/imagem mantidos; HIGH10/JAR11/imagem permanecem. Tomcat core/EL/WebSocket10.1.60 foram conferidos nos dois JARs locais. Fonte Apache informa que10.1.58 indicada inicialmente não foi publicada;10.1.60 é versão disponível com correções posteriores. Os dois CRITICAL exibidos no JAR de transações são Spring47884/47890. Fluxo/imagens/Compose/Scan verdes; Transações #194 e Processador #176 também passaram. Integração aguarda checks dos registros documentais. Este registro não apaga a baseline anterior nem encerra a política geral.

## Atualização Jackson — B08.6b.2 integrado

Baseline e fontes dos cinco HIGH registradas no backlog antes da resolução. BOM 2.21.7 aplicado nos dois POMs; JARs locais confirmam core/databind e demais módulos 2.21.7, annotations 2.21 conforme BOM. Verify local 168/75 passou, sem testes de infraestrutura por ausência do engine local. Suítes reais e novo inventário precisam comprovar regressão e ausência dos cinco IDs em cada alvo antes da integração. Nenhum ignorefile, supressão ou aprovação global de segurança. Tomcat já integrado na PR #123/175e139 após sete checks finais verdes em 2cece9b.

Resultado Jackson: PR #125/35c4087 integrada após sete gates verdes do head07df2f0. Inventory #8/run37868732324, log completo dos quatro alvos: nenhum dos cinco IDs Jackson, cobertura71/214, HIGH5/JAR6/imagem e CRITICAL2. Artefato11589766080, SHA25660a39d12daed75edc1ddde9b5022e478d8c71f1be08d4e965cbb20a4bff54f61. Preparação inicial acima registra o estado anterior ao aceite. Restam quatro HIGH RabbitMQ client, um JDBC, OpenSSL nas imagens e dois CRITICAL Spring.

## Cliente RabbitMQ — B08.6b.3 integrado

Baseline e fontes no backlog antes da resolução: amqp-client5.25.0→5.34.0, preservando Spring AMQP3.2.12/Boot3.5.16/Java21. Regressão real e ausência dos quatro IDs em todos os alvos ainda exigidas; nenhuma supressão ou aprovação geral. Runtime: metadata oficial consultada de21-jre-jammy/21.0.12.1_1-jre-jammy aponta ao mesmo digest atual, sem candidata corrigida identificada; [Ubuntu](https://ubuntu.com/security/CVE-2026-84782) indica libssl3 .30 em Jammy. Trocar só a tag não corrige o achado; baseline/digest atualizado precisam de scan antes de adotar.

Inventory #10 bloqueou o aceite Rabbit: quatro IDs removidos, porém Netty transitivo4.1.135 adicionou59901 HIGH/75595 CRITICAL. Cobertura79/222 inclui sete Netty módulos e jctools-core embutido; HIGH2/3 e CRITICAL3. Nova baseline no backlog: netty.version4.1.137.Final para os dois POMs, mesma linha Boot; seis IDs devem desaparecer e todos os gates repetir. Não excluir dependências nem ocultar o achado. Fonte vendor75595 HIGH/scanner CRITICAL preservados; condição não é prova de exploração no aplicativo.

**B08.6b.3 integrado:** PR #126/b5e001f, sete gates verdes em5f5e406; Inventory11 seis IDs ausentes, cobertura79/222, HIGH1/JAR2/imagem CRITICAL2. Evidência completa em spec9.72. Netty transitivo corrigido antes do merge, sem excluir bibliotecas ou reduzir testes.

## PostgreSQL JDBC — B08.6b.4 integrado

Baseline no backlog antes da resolução:42.7.11→42.7.12, CVE-2026-54291, condição channelBinding=require. Correção na mesma linha sem alterar TLS; novo inventário dos quatro alvos e sete gates ainda exigidos. Rabbit/Netty integrado; Spring/OpenSSL permanecem pendentes, sem aprovação global.

## Disposição dos achados restantes — 2026-10-09

Inventory #13/run37871930354 do head96f6f7a validou quatro relatórios completos:79 pacotes por JAR,222 por imagem; HIGH0/JAR1/imagem, CRITICAL2/alvo. JDBC54291 ausente; PR #127/f342d3f integrada após sete gates verdes. Identidade, digest e testes completos em spec9.73. As imagens repetem as bibliotecas dos JARs: três IDs únicos restantes, não somar ocorrências como CVEs distintos.

| ID/componente instalado | Alvos e severidade | Condição e evidência disponível | Correção/ação e lacuna |
|---|---|---|---|
| [47884 — spring-webmvc6.2.19](https://spring.io/security/cve-2026-47884/) | Quatro alvos; scannerCRITICAL/vendorMEDIUM | XsltView, mapeamento amplo /** e nome de view implícito. Controller de aplicação REST/ResponseEntity; buscas e configuração não mostram XSLT/views. | Vendor6.2.20 Enterprise ou7.0.9 OSS. Decidir migração coerente Boot/Framework ou suporte; não inserir Framework7 isolado no Boot3. Busca não é prova dinâmica ou exceção. |
| [47890 — spring-webmvc6.2.19](https://spring.io/security/cve-2026-47890/) | Quatro alvos; scannerCRITICAL/vendorLOW | SSE com fragmentos de views/dados do atacante. Não encontrados SseEmitter, ServerSentEvent, FragmentsRendering ou text/event-stream na produção consultada. | Mesmas linhas corrigidas do vendor. Evidência estática insuficiente para afirmar não afetado; decisão de direção pendente. |
| [84782 — libssl3 3.0.2-0ubuntu1.29](https://ubuntu.com/security/CVE-2026-84782) | Duas imagens; scanner/vendorHIGH | Retransmissão DTLS durante escrita parcial suspensa pode divulgar memória ou derrubar processo. Presença do pacote comprovada; exploração e uso DTLS não testados. | Jammy corrigido em3.0.2-0ubuntu1.30. Consulta registrada em8/10 não identificou digest Java21JREJammy oficial corrigido. Selecionar candidata/digest e provar patch/ausência do ID por scan antes da adoção; não instalar pacote manual ou trocar só tag. |

Mapeamento estático em produção: TransacaoController é @RestController com POST/transacoes e GET/transacoes/{id}, retorno ResponseEntity com DTO; nenhum outro @Controller, WebMvcConfigurer, ViewResolver ou classes de views/SSE encontradas. application.yml dos serviços não configura resolver/view; processador expõe health. Reexaminar ao mudar dependências/configuração; não extrapolar para bibliotecas, autoconfiguração, infraestrutura externa ou prova de ausência de vulnerabilidade.

**Direção escolhida em2026-10-15:** João autorizou migrar plataforma e imagem corrigidas, com baseline revisada e testes completos antes de fechar v1. B08.6c/spec§9.94 registra antes da resolução Boot4.0.8/Framework7.0.9 e Temurin21Noble pinada com pacote OpenSSL corrigido na metadata oficial. Implementação e validação em andamento; três IDs continuam abertos até os quatro inventários finais comprovarem correção e cobertura. Não houve aceite temporário de risco, contratação, ignorefile ou supressão. Inventário verde permite revisar dados válidos, sem aprovar segurança/publicação; implantação externa continua sem autorização.

## Migração B08.6c — primeiro inventário e correções complementares

Inventory99/run38798451402/head8ff6c11, checkouta29cd87f, archive12003166825/digest2c95ccf71d6c52d4554b15275cbd6e260807d576f83a4a536d92e2efd2a578b8: quatro relatórios reconhecem100pacotes/JAR236/imagem. Spring47884/47890 e OpenSSL84782 ausentes, porém HIGH10/CRITICAL3 por alvo impedem o aceite. O BOM da plataforma inclui versões com achados, e Flyway ainda requer Jackson2. Não suprimir nem excluir biblioteca necessária.

| Achados observados | Origem/condição revisada | Ação antes do aceite |
|---|---|---|
| Tomcat65182/65905/68525, scannerCRITICAL | Restrições declarativas de segurança, replay DIGEST e redirecionamento FORM; [Apache](https://tomcat.apache.org/security-11.html) classifica respectivamente Important/Low/Low. Condição não é prova de exploração no CredPay. | Substituir11.0.24 por11.0.27/core/EL/WebSocket na mesma linha11, baseline/checksums em spec9.94; scan e regressão completos. |
| Jackson89407/89425/68497/91776/91777, scannerHIGH nas duas linhas | Parsers numéricos/limites de token, tratamento de exceções, cache de type IDs e referências; [release3.1.7](https://github.com/FasterXML/jackson/wiki/Jackson-Release-3.1.7) e [baseline2.21.7](https://github.com/FasterXML/jackson/wiki/Jackson-Release-2.21.7). Não houve exploração reproduzida. | Jackson3 BOM3.1.7 e Jackson2 BOM2.21.7 específico para transitivo Flyway. Preservar sanitização/coerção/contratos e conferir as duas linhas nos quatro relatórios finais. |

Overrides têm necessidade concreta para impedir regressão de segurança do BOM. Metadados/baseline registrados antes da resolução; resultados corrigidos ainda pendentes. Histórico acima permanece como evidência do estado anterior, sem aceite residual automático.

**Resultado dos patches — Inventory100:** run38827148221/head a089e5c, checkoutaeaf429772a2dc89137ce485c5541e800b7f2266; artifact12015274569/digestcdcc87664378764dea9edaca343842edd53fc9d65f1481778c044771b91f2e5f conferido. Quatro alvos completos com100pacotes/JAR236/imagem, HIGH0/CRITICAL0/UNKNOWN0; três IDs originais e oito IDs complementares ausentes. Todos98JARs aninhados reconhecidos; composição29entradas8saídas explicada em spec9.94, sem perda de cobertura ou exclusão.

Restam3MEDIUM/JAR e25MEDIUM22LOW/imagem. Java: Rabbit client5.34.0, CVE-2026-106121/106122/106123, scanner indica correções5.36.1/5.36.0/5.35.0. Preservados para triagem contínua; este incremento não declara inventário vazio, aprovação geral de segurança, exploração reproduzida ou suporte a dinheiro real. Histórico de propostas/estados preparatórios acima não substitui esse resultado.

**Aceite final B08.6c:** PR #149/7e58bde integrada após oito gates verdes em4d41dca. Inventory101/run38828265557/archive12015653544/SHA256a19f3a29da6c2dd958d777c230ff7428e4945c233b1d3b672f375a354de722e0 reconfirmou quatro alvos completos100/236, HIGH0/CRITICAL0/UNKNOWN0 e composição conhecida. Images112 executou dpkg-query nos dois apps e confirmou libssl3t64/openssl3.0.13-0ubuntu3.16 completos. Spring47884/47890, OpenSSL84782 e os achados HIGH/CRITICAL complementares acima ficam corrigidos nesta baseline; demais achados continuam visíveis. Evidências/testes finais em spec9.94. Sem aceite temporário, supressão ou autorização de implantação externa.

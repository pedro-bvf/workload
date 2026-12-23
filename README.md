# Workload

Protótipo de uma vista individual de atividade mensal. Os registos de exemplo são fictícios e estão em `src/main/resources/demo/activity.json`.

O ficheiro de demonstração e os resumos mensais da API agrupam os registos em `tasks`, `reviews` e `training`. Cada lista tem os seus próprios campos e identifica o tipo de atividade sem precisar de `kind`.

## Estrutura do backend

O código Java fica em `src/main/java/pt/workload`. Cada tipo tem um ficheiro próprio.
`WorkloadApplication` inicia a aplicação.

O projeto tem seis pacotes principais. Apenas `model`, `service` e `integration` têm subpacotes.

| Pacote | Responsabilidade |
| --- | --- |
| `config` | Configurações do Jira, GitLab, HTTP e sincronização. O record `Secret` oculta os tokens em texto e JSON. |
| `data` | Acesso aos registos, capacidades e datas de corte da demonstração. |
| `integration` | `JsonHttpClient` é o cliente HTTP partilhado. O subpacote `sync` gere a base local H2. `jira` e `gitlab` agrupam os clientes e serviços de cada integração, com os respetivos records no subpacote `model`. |
| `model.activity` | `ActivityData` reúne listas de `TaskEntry`, `ReviewEntry` e `TrainingEntry`. Tarefas e revisões partilham `MergeRequestInfo`. |
| `model.summary` | Reúne os resumos mensais, os estados de carga (`LoadSignalEnum`) e a resposta da API (`Dashboard`). |
| `service` | `MonthlyWorkSummaryService` coordena o cálculo mensal. `calculator` contém os cálculos de tarefas, revisões e formação. `LoadSignalCalculator` classifica a carga de trabalho. |
| `web` | `ActivityController` trata as rotas e valida o mês selecionado. |

A API `/api/atividade` devolve em `loadSignal` o código do enum, por exemplo `ABOVE_CAPACITY`. O frontend traduz estes códigos em `activity.js`.

Os testes ficam em `src/test/java/pt/workload`. O teste da API fica na raiz e os testes de integração em `integration.jira` e `integration.gitlab`. Os restantes acompanham os pacotes das classes testadas.

Executa `mvn test` para validar as rotas e os resumos mensais com dados fictícios.

## Executar

Requer Java 21 e Maven. Na pasta do projeto:

```sh
mvn spring-boot:run
```

Abre [a vista de atividade](http://localhost:8080/atividade) e seleciona um mês para consultar os registos.

O seletor no cabeçalho alterna entre **Dados fictícios** (por defeito) e
[**Dados reais**](http://localhost:8080/atividade?dados=reais). Em modo real,
seleciona o colaborador e, quando houver vários anos, o ano. A vista apresenta
a última sincronização de cada serviço, cartões filtráveis e evolução mensal.
Um traço indica que não há dados sincronizados para essa fonte e mês. O gráfico
usa tarefas concluídas, MR integrados e MR revistos. A capacidade, formação e
feedback da simulação ficam fora deste modo.

A API local `/api/atividade/real` lista os usernames. Com `?user=utilizador`
devolve os meses disponíveis. O acesso é restrito ao computador local e não
há autenticação individual. Não exponhas esta API através de um proxy.
Cada sincronização publica um resumo em `.workload/dashboard/` por username,
preservando a outra fonte e os restantes meses. Confirma que os usernames
correspondem à mesma pessoa em ambas as plataformas. Se já tinhas uma base
anterior a esta funcionalidade, repete a sincronização incremental de cada fonte.
Recarrega a página ou volta a clicar em **Dados reais** para ler as atualizações.

A demonstração abre em dezembro de 2026. A seleção do mês acompanha a navegação entre
Visão geral, Tarefas, GitLab, Perfil e formação e Feedback privado. Em Evolução,
seleciona um mês para regressar à visão geral. O feedback é uma simulação local
e as respostas desaparecem ao mudar de vista. O perfil é fictício.

Em **Perfil e formação**, cada conclusão mostra o código, o nome e a data.
Os exemplos de novembro e dezembro agrupam manualmente os registos equivalentes
num único percurso. As inscrições e os outros registos são exemplos fixos,
independentes do mês. Não há sincronização com a plataforma de formação.

## Prova de conceito com Jira e GitLab

O arranque do Workload e o comando `mvn test` deixam as consultas externas desativadas.
Os testes de integração usam o perfil Spring `poc` e só são executados com a
propriedade de sistema `workload.poc` correspondente ao serviço.

O ficheiro [application-poc.properties](src/test/resources/application-poc.properties)
define os endereços das APIs, a chave Jira, o projeto GitLab, o número do merge
request e os tempos de espera. Configura apenas as variáveis de ambiente do
serviço que queres testar. Guarda as credenciais fora do repositório.

| Serviço | Variáveis de ambiente |
|---|---|
| Jira Cloud | `JIRA_EMAIL`, `JIRA_TOKEN` com leitura de tarefas e utilizadores e `JIRA_CLOUD_ID` |
| GitLab | `GITLAB_TOKEN` com `read_api` |

Para obter o identificador do Jira, consulta o campo `cloudId` em
[tenant_info](https://mercadonait.atlassian.net/_edge/tenant_info).
Usa um token Atlassian com scopes para o endereço `api.atlassian.com`.

### Sincronização local

Na raiz do projeto, executa um comando de cada vez. O script pede o token sem o
mostrar se a variável de ambiente ainda não estiver definida. Para Jira também
pede o teu email e o Cloud ID se necessário. Os comandos Maven abaixo usam a mesma base.

```sh
./sync.zsh all pferrevi,sperher 2026
```

O comando `all` executa primeiro o Jira e depois o GitLab, mesmo que o Jira falhe.
Cada processo recebe apenas o token do respetivo serviço. O script indica no fim
se algum serviço falhou. Os resultados publicados com sucesso ficam disponíveis.
Usa nomes separados por vírgulas, sem espaços. Repetições são ignoradas.
Sem ano, o script usa o ano atual de Lisboa. Para o ano em curso, recolhe desde
janeiro até ao momento da consulta. Para anos anteriores, inclui os doze meses.
A recolha é anual e a navegação no dashboard continua a ser trimestral.

Para sincronizar apenas uma fonte ou um ano anterior, podes usar estes comandos.

```sh
./sync.zsh jira pferrevi,sperher 2026
./sync.zsh gitlab pferrevi,sperher 2025
```

Por defeito, cada comando corre uma vez. Para repetir uma hora depois de cada
execução, usa `WORKLOAD_SYNC_INTERVAL=3600 ./sync.zsh gitlab pferrevi,sperher`.
O processo fica em primeiro plano até Ctrl+C ou falha. Não há tarefas em segundo
plano no arranque da aplicação.

A primeira sincronização preenche `.workload/activity.mv.db` (H2). O diretório
fica fora do Git e sobrevive a `mvn clean`. Contém dados de atividade locais
sem encriptação aplicacional. Protege o acesso à pasta. A sincronização não guarda
tokens, texto dos comentários ou descrições de MR. Os relatórios completos ficam na consola e os resumos mensais alimentam a vista real.

Cada execução volta a verificar a conta autenticada e as listas visíveis.
A base separa os dados por serviço, instância e conta que fez a consulta.
Os registos que já não aparecem na pesquisa ficam fora do relatório, embora
as cópias anteriores possam permanecer em disco.

- Jira pede inicialmente as chaves e datas de atualização. Carrega os campos em
  grupos de até 50 tarefas novas ou alteradas e obtém os respetivos históricos.
- GitLab percorre as listas de MR e verifica `updated_at` por projeto e número.
  Reutiliza históricos, comentários, aprovações e detalhes já consultados.
  Um novo colaborador pode aproveitar os dados de projetos partilhados.
- A gravação é feita por recurso concluído. Interrupções preservam o trabalho
  terminado. Os totais na consola indicam recursos reutilizados e atualizados,
  incluindo listas vazias. Um MR pode originar vários recursos.

Em `application-poc.properties`, `workload.sync.directory` define a pasta e
`workload.sync.max-age` limita a reutilização a sete dias por defeito.
Alterações que não atualizem a data na origem, como algumas mudanças de
pipeline ou permissões, podem demorar até à revalidação. Para forçar uma nova
leitura dos dados da consulta, acrescenta `-Dworkload.sync.full=true` ao Maven.
Uma versão sem data é sempre consultada de novo.

### Consultar um colaborador

Por defeito, cada teste usa a conta autenticada e verifica também a tarefa ou o
MR de exemplo. Para consultar outra pessoa, substitui `utilizador` pelo username
empresarial sem `@`. Mantém o teu próprio `JIRA_EMAIL` e os teus tokens.

```sh
JIRA_TOKEN="$JIRA_TOKEN" mvn test -Dtest=JiraIntegrationTest -Dworkload.poc=jira -Dworkload.user=utilizador
GITLAB_TOKEN="$GITLAB_TOKEN" mvn test -Dtest=GitLabIntegrationTest -Dworkload.poc=gitlab -Dworkload.user=utilizador
```

- O Jira procura o username em `mercadona.com` e `mercadona.es` e exige
  uma única conta confirmada por email exato e visível. Se houver ambiguidade,
  usa `JIRA_EMAIL_DOMAIN=mercadona.es ./sync.zsh jira sperher 2026` para restringir
  a pesquisa a um domínio. O relatório usa o respetivo `accountId` para atribuições
  atuais e históricas.
- O GitLab procura o username exato e usa o ID do colaborador para autoria,
  comentários e aprovações. Para incluir projetos em que a pessoa apenas revê
  código, adiciona os respetivos caminhos a `GITLAB_PROJECTS`.

Com username explícito, os testes omitem a tarefa e o MR de exemplo. Se a conta
não puder ser confirmada, a execução desse teste termina sem gerar o relatório.
Os resultados incluem apenas os dados acessíveis às credenciais usadas e ficam na
consola. A vista real utiliza os resumos da última sincronização.

### Jira

```sh
JIRA_TOKEN="$JIRA_TOKEN" mvn test -Dtest=JiraIntegrationTest -Dworkload.poc=jira
```

O teste confirma a conta e a tarefa configurada. Depois consulta as tarefas da
conta em projetos acessíveis e percorre o histórico de cada uma. Por defeito,
mostra outubro, novembro e dezembro de 2026 até ao instante da consulta em Lisboa.
As propriedades `jira.report.*` definem o início, o fuso, os campos de sprint e
esforço e os estados de conclusão e espera.

- Cada tarefa conta uma vez por mês. Uma tarefa em aberto no início transita.
  As restantes entram quando são recebidas ou reabertas sob responsabilidade da conta.
  O último estado durante a atribuição determina o resultado. Passar de resolvida
  a fechada não soma outra conclusão. As transferidas ainda em aberto ficam separadas.
- Bloqueadas e fora do prazo são subconjuntos das abertas no corte. O prazo tem de
  ser anterior ao dia do corte. Os minutos por estado incluem noites e fins de semana.
- Tipo, prioridade, etiquetas, sprints, esforço e horas usam os valores atuais.
  Uma tarefa pode aparecer em vários sprints ou etiquetas. As horas acumuladas na
  tarefa podem incluir outros colaboradores e períodos. Evita somar os totais mensais.
- A tabela de preenchimento usa os valores atuais dos campos devolvidos pela pesquisa.
  Exclui descrições, comentários, anexos e registos individuais de trabalho.
  Cada coluna apresenta tarefas preenchidas sobre tarefas distintas do período e a
  percentagem. Uma tarefa presente em vários meses conta uma vez no período.
  Ausências, nulos, texto em branco e coleções vazias contam como vazios. Zero e
  falso contam como preenchidos. Um traço indica que não houve tarefas.

O perfil Maven `poc-console` é ativado por `-Dworkload.poc` e exclui a saída
da consola e as propriedades do XML do Surefire em ambas as integrações.

### GitLab

```sh
GITLAB_TOKEN="$GITLAB_TOKEN" mvn test -Dtest=GitLabIntegrationTest -Dworkload.poc=gitlab
```

Para consultar vários colaboradores de uma vez, usa `workload.users` em vez de
`workload.user`. Ambos os testes aceitam `-Dworkload.year=2026` para uma consulta
anual. Sem essa propriedade, a execução direta pelo Maven mantém o trimestre
configurado em `jira.report.start` ou `gitlab.report.start`.

```sh
GITLAB_TOKEN="$GITLAB_TOKEN" mvn test -Dtest=GitLabIntegrationTest \
  -Dworkload.poc=gitlab -Dworkload.users=utilizador1,utilizador2
```

A consola apresenta um relatório por pessoa. Cada colaborador mantém o âmbito
da consulta individual. A recolha ignora nomes repetidos, percorre cada projeto
partilhado uma vez e reutiliza as páginas de comentários, aprovações, histórico
e detalhes de cada MR identificado pelo projeto e número. As pesquisas de autoria
continuam a ser individuais. Os recursos sincronizados ficam disponíveis para execuções seguintes.

Por defeito, o teste consulta até quatro MR em paralelo. Ajusta com
`-Dgitlab.report.parallelism=2` (de 1 a 8). Se o GitLab responder com HTTP 429,
a recolha é interrompida. Aguarda antes de repetir com menos pedidos em paralelo.

Sem username, o teste consulta a conta e o merge request configurado. Mostra a autoria,
as datas e a presença da chave Jira no título, branch ou descrição.
A pesquisa desta referência é local e dispensa credenciais do Jira.

A consola apresenta outubro, novembro e dezembro de 2026 até ao instante da
consulta, no fuso de Lisboa. Para outro trimestre, altera `gitlab.report.start`
e, se necessário, `gitlab.report.zone`.

- **Próprios** inclui os MR da conta em todos os projetos acessíveis. Cada criação,
  integração e fecho conta no mês em que ocorre. Os abertos incluem os transitados
  à data de corte. O tempo médio vai da criação à integração dos MR integrados no mês.
- **Colaboração** abrange os projetos dos MR próprios recolhidos e os de
  `GITLAB_PROJECTS` (caminhos separados por vírgula, por defeito `gitlab.project`).
  Conta uma revisão por MR de outro autor e mês com comentário ou aprovação datados.
  As aprovações estão incluídas nas revisões. A atribuição como revisor, por si só,
  não conta. Comentários podem incluir conversas sem revisão de código.
- Cada linha identifica o repositório, o MR, as possíveis chaves Jira e a última
  pipeline observada na consulta. O estado da pipeline pode ter mudado desde o
  mês apresentado. A consola assinala lacunas no histórico ou nas aprovações.

No IntelliJ, cria uma configuração JUnit para a classe pretendida e usa
`-Dworkload.poc=jira` ou `-Dworkload.poc=gitlab` nas opções da JVM.
Se faltar uma credencial, o teste selecionado falha antes de fazer pedidos HTTP.
Os dados reais ficam na base local de sincronização e não são enviados para o painel de demonstração.

## Como ler os dados

Na **Visão geral**, os painéis ficam sempre abertos. O resumo de merge requests mostra as contagens em lista. «Criados» corresponde aos merge requests próprios do mês.

Na **Visão geral** e em **Tarefas**, o painel «Tarefas» mostra os mesmos seis indicadores mensais.

Em **Tarefas** e **GitLab**, o resumo fica sempre aberto e mostra os totais do mês, mesmo com filtros ativos. Selecionar um indicador destaca o cartão e abre a lista correspondente. Voltar a selecioná-lo desmarca o cartão e mantém a lista aberta. Em Tarefas, o resumo inclui os pontos de atenção. No GitLab, separa os merge requests próprios da colaboração.

Em **GitLab**, os painéis **Filtros** e **Lista de merge requests** começam
fechados. Em **Merge requests**, escolhe um cartão de «Próprios» ou «Colaboração».
O painel **Filtros** contém apenas aplicação e pipeline. Estas escolhas mantêm-se
ao mudar de cartão ou ao desmarcá-lo. «Revistos» inclui os que aprovaste. «Aprovados» mostra
apenas aqueles em que deste aprovação no mês. Cada merge request revisto
aparece uma vez, mesmo com várias revisões. O estado é o da data de corte.
Abre um registo para consultar as datas, a pipeline e as aprovações.
Os dados são simulados e o fecho do MR é independente do fecho da tarefa Jira.

Em **Tarefas**, o painel «Tarefas» apresenta os seis estados do Jira. O total
«Concluídas» reúne «Resolvidas» e «Fechadas». Seleciona os cartões de estado
para consultar cada grupo separadamente ou combinar vários estados.
Usa os cartões «Recebidas» ou «Transitadas» para escolher a origem e «Fora do prazo»
para consultar as tarefas ainda em aberto cujo prazo terminou até à data de corte.
Estas escolhas combinam-se com os estados e mantêm-se até serem desmarcadas,
até limpares os filtros ou mudares de mês.
Os restantes painéis começam fechados. Abre **Filtros** para escolher
tipo Jira, aplicação, prioridade e etiquetas. A lista única inclui recebidas e transitadas.
Selecionar um cartão abre a lista. Valores do mesmo grupo funcionam como
alternativas e grupos diferentes aplicam-se em conjunto. Cada cartão mostra
quantas tarefas correspondem ao valor com os outros grupos aplicados.
Uma tarefa com várias etiquetas aparece uma única vez. Usa **Limpar filtros**
para repor a lista. A seleção é limpa quando mudas de mês. O resumo mensal
e os pontos de atenção referem-se sempre ao mês completo até à data de corte.

A simulação usa as datas
de início, testes, resolução e fecho até à data de corte do mês. Tarefas em aberto
com bloqueio aparecem em «Em espera». Resolvidas e fechadas contam uma única vez
como concluídas, no mês da resolução.

- Na Visão geral, «Tarefas por origem» separa as tarefas transitadas do mês anterior das recebidas no mês selecionado. As colunas «Concluídas» e «Em aberto» somam os mesmos totais apresentados no resumo de tarefas.
- O painel «Merge requests» mostra quantos merge requests distintos foram revistos no mês. Várias rondas no mesmo mês contam uma vez. As revisões informais de tarefas não são contabilizadas.
- As formações aparecem no mês em que foram concluídas. São somadas as horas registadas e assinaladas as durações em falta.
- A vista descreve atividade registada. Em modo de demonstração, os dados representam uma única pessoa fictícia.
- O gráfico e a pontualidade consideram as tarefas atribuídas no mês e o estado no fim desse mês. O resumo conta todas as conclusões pela data de conclusão, incluindo tarefas transitadas. A evolução parte de zero pendentes no início do ano de demonstração.
- Na simulação, os merge requests criados pertencem ao mês de atribuição da tarefa. A demonstração associa até um merge request por tarefa, através de `mergeRequest` e `mergedDate`. As revisões são eventos independentes.
- A capacidade mensal de demonstração varia entre 80 e 120 horas e está definida em `DemoActivityRepository`. A carga compara a soma do esforço estimado das tarefas atribuídas com essa capacidade; não inclui revisões nem formação.
- Os avisos surgem abaixo de 50% ou acima de 100% da capacidade. São sinais de carga atribuída, não diagnósticos nem classificações de desempenho. Antes de os usar com dados reais, é preciso considerar complexidade, trabalho não registado, disponibilidade, autonomia e feedback do colaborador.
- O gráfico compara horas atribuídas com capacidade e mostra a proporção de tarefas concluídas. O detalhe indica tarefas em aberto e prazos ultrapassados no fim do mês.
- A navegação avança por grupos fixos de três meses, de janeiro a março, abril a junho, julho a setembro e outubro a dezembro de 2026. Para em dezembro; a atividade de outro ano fica separada. Dezembro inclui dados até ao dia 21.

O serviço mensal calcula os indicadores em Java. A API JSON fornece o resumo à página HTML. A página usa JavaScript nativo e barras HTML.

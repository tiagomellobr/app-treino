# Treino

Sistema de monitoramento de treinos de natação. Registra sessões, calcula a carga de
cada treino (TSS) e acompanha fitness, fadiga e forma pelo modelo PMC
(*Performance Management Chart*), com projeção dos treinos planejados até a próxima prova.

Inclui um [app Android offline](android/README.md) que consome o mesmo formato de dados.

## Stack

Symfony 7.4 · PHP 8.4 · FrankenPHP · PostgreSQL 16 · Docker · Tailwind CSS · Stimulus · Turbo · Chart.js

Autenticação, registro, verificação de e-mail, recuperação de senha, perfil e painel
EasyAdmin vêm do bundle `tdmsistemasweb/core-bundle`, que configura security e doctrine
via `prependExtension` — o app não repete essa configuração.

## Como funciona

### TSS — carga da sessão

Cada **tipo de treino** tem um *Intensity Factor* (IF) entre 0,50 e 1,50. O TSS de um
treino é calculado automaticamente ao salvar (lifecycle hooks `PrePersist` / `PreUpdate`):

```
TSS = (minutos × IF²) ÷ 60 × 100
```

### PMC — fitness, fadiga e forma

`src/Service/PMCService.php` implementa o modelo de supercompensação com médias
exponenciais sobre a série diária de TSS:

```
CTL (Fitness, 42 dias) = CTL_ant × e^(−1/42) + TSS × (1 − e^(−1/42))
ATL (Fadiga,   7 dias) = ATL_ant × e^(−1/7)  + TSS × (1 − e^(−1/7))
TSB (Forma)            = CTL_ontem − ATL_ontem
```

O cálculo precisa do **histórico completo** de treinos: o serviço itera desde o primeiro
treino para que CTL e ATL convirjam antes da janela exibida no gráfico.

### Análise

- `TrainingAnalysisService` — veredito do estado atual: zona de forma, *ramp rate*
  (ganho de CTL por semana), razão aguda:crônica, monotonia, consistência e projeção
  dos treinos planejados até a próxima prova.
- `TrainingSessionAnalysisService` — análise de uma sessão isolada: intensidade, carga
  relativa ao fitness, forma antes e depois, comparação com sessões do mesmo tipo e
  efeito na próxima prova.

Cada item recebe um tom (`good` · `neutral` · `info` · `warn` · `danger`) que o template
traduz em cor.

## Domínio

| Entidade | Arquivo | Descrição |
|----------|---------|-----------|
| `TrainingType` | [src/Entity/TrainingType.php](src/Entity/TrainingType.php) | Categorias de treino do usuário: nome, descrição, cor e `intensityFactor` (0,50–1,50). |
| `Training` | [src/Entity/Training.php](src/Entity/Training.php) | Sessão: data, duração, distância, notas, flag `planned` e TSS calculado. |
| `Event` | [src/Entity/Event.php](src/Entity/Event.php) | Prova com data e cor, usada como alvo nas projeções. |

**Propriedade dos dados:** todo `Training`, `TrainingType` e `Event` pertence a um `User`.
Os repositórios expõem `findByUser()` / `findOneByUserAndId()` — os controllers sempre
passam `$this->getUser()`. Nenhuma consulta roda sem o filtro de usuário.

## Rotas

| Rota | Função |
|------|--------|
| `/` · `/dashboard` | Gráfico PMC e análise do estado atual |
| `/trainings` | Listar, criar, ver, editar, concluir e excluir treinos |
| `/training-types` | CRUD de tipos de treino |
| `/events` | CRUD de provas |
| `/export` · `/export/download` | Backup JSON (mesmo formato do app Android) |
| `/admin` | Painel EasyAdmin (ROLE_ADMIN) |
| `/login` · `/register` · `/reset-password` · `/profile` | Fornecidas pelo core-bundle |

## Instalação

```bash
cp .env-example .env          # ajuste APP_SECRET, MAILER_DSN etc.
make build
make install                  # sobe containers + composer install
make migrate
make create-user EMAIL=admin@example.com NAME="Admin" PASS=secret ADMIN=1
```

App em `http://localhost`.

## Comandos

```bash
make up            # sobe containers
make down          # para containers
make install       # instala dependências
make migrate       # roda migrations pendentes
make migration     # gera migration a partir do diff das entidades
make cache-clear   # limpa cache do Symfony
make tailwind      # recompila Tailwind em watch (dev)
make tailwind-build# compila Tailwind minificado (produção)
make shell         # bash no container
make logs          # tail dos logs
make help          # lista todos os alvos
```

Comandos Symfony diretos:

```bash
docker compose exec app php bin/console <comando>
docker compose exec app composer <comando>
```

## Exportar dados para o app Android

```bash
docker compose exec app php bin/console app:export-json --email voce@exemplo.com -o treino.json
```

Ou pela interface web em `/export`. No celular: **Ajustes → Importar JSON**
(a importação substitui todos os dados do aplicativo).

## Variáveis de ambiente

| Variável | Finalidade |
|----------|-----------|
| `DATABASE_URL` | DSN do PostgreSQL |
| `MAILER_DSN` | Transporte de e-mail |
| `MESSENGER_TRANSPORT_DSN` | Transporte do Messenger |
| `APP_SECRET` | Segredo da aplicação |
| `REGISTRATION_ENABLED` | Liga/desliga o registro público |
| `RECAPTCHA_SITE_KEY` / `RECAPTCHA_SECRET_KEY` | reCAPTCHA v3 (vazio = desativado) |
| `DEFAULT_URI` | URL base para links gerados fora do contexto HTTP |
| `GOOGLE_ANALYTICS_ID` | ID do GA (vazio = desativado) |

## Assets

- Tailwind compilado pelo `symfonycasts/tailwind-bundle`
- JS via Symfony AssetMapper + `importmap.php`
- Gráficos com `symfony/ux-chartjs` (Chart.js 4.x)

## Testes

```bash
docker compose exec app vendor/bin/phpunit
```

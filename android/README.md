# Treino — versão Android

App nativo offline (Kotlin + Jetpack Compose + Room). Sem login, sem API, sem internet:
todos os dados ficam no SQLite do aparelho.

## Funcionalidades

- **Painel (PMC)** — gráfico CTL/ATL/TSB com projeção dos treinos planejados e marcadores de evento.
- **Análise** — veredito do dia, ramp rate, carga aguda:crônica, monotonia, consistência,
  projeção até a próxima prova, carga por semana e distribuição por tipo.
- **Treinos** — registrar, planejar, editar, concluir e excluir; TSS calculado automaticamente.
- **Análise por sessão** — intensidade, carga relativa ao fitness, impacto no PMC, comparação
  com sessões do mesmo tipo e efeito na próxima prova.
- **Tipos de treino** — nome, cor, descrição e Intensity Factor (0,50–1,50).
- **Eventos** — provas com data e cor, usadas na projeção.
- **Backup** — exportar/importar JSON (mesmo formato do app web).

## Fórmulas

```
TSS = (minutos × IF²) ÷ 60 × 100
CTL = CTL_ant × e^(−1/42) + TSS × (1 − e^(−1/42))
ATL = ATL_ant × e^(−1/7)  + TSS × (1 − e^(−1/7))
TSB = CTL_ontem − ATL_ontem
```

## Build

Requer JDK 17 e Android SDK (compileSdk 35). `android/local.properties` aponta para o SDK.

```bash
cd android
./gradlew assembleDebug              # ou gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Trazer os dados do app web

```bash
docker compose exec app php bin/console app:export-json --email voce@exemplo.com -o treino.json
```

Copie o arquivo para o telefone e use **Ajustes → Importar JSON**.
A importação substitui todos os dados do aplicativo.

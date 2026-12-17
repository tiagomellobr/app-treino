<?php

namespace App\Service;

use App\Entity\Event;
use App\Entity\Training;

/**
 * Builds a descriptive, rule-based report of the athlete's current training
 * state on top of the PMC model: form zone, ramp rate, acute:chronic ratio,
 * monotony, consistency, and a projection of the planned sessions up to the
 * next event.
 *
 * Every item carries a tone (good | neutral | info | warn | danger) the
 * template maps to colours.
 */
class TrainingAnalysisService
{
    /** Race-day TSB window considered ideal for arriving fresh but still fit. */
    private const RACE_TSB_MIN = 5.0;
    private const RACE_TSB_MAX = 25.0;

    /** Healthy CTL gain per week. */
    private const RAMP_MIN = 3.0;
    private const RAMP_MAX = 6.0;

    public function __construct(private readonly PMCService $pmc)
    {
    }

    /**
     * @param Training[] $done      completed sessions, full history
     * @param Training[] $upcoming  planned sessions dated today or later
     */
    public function analyze(
        array $done,
        array $upcoming,
        int $overdueCount,
        ?Event $nextEvent,
        \DateTimeImmutable $today,
    ): array {
        if (empty($done)) {
            return ['hasData' => false];
        }

        // 42 days of history ending today (last entry = today).
        $hist   = $this->pmc->calculate($done, $today->modify('-41 days'), $today);
        $now    = end($hist);
        $daily  = array_column($hist, 'tss');
        $last7  = array_slice($daily, -7);
        $last28 = array_slice($daily, -28);

        $ctl = $now['ctl'];
        $atl = $now['atl'];
        $tsb = $now['tsb'];

        $ramp       = $ctl - $hist[count($hist) - 8]['ctl'];
        $tss7       = array_sum($last7);
        $tss28      = array_sum($last28);
        $monotony   = $this->monotony($last7);
        $daysActive = count(array_filter($last28, static fn ($v) => $v > 0));
        $streak     = $this->streak($daily);
        $sinceLast  = $this->daysSinceLast($daily);

        $earliest     = min(array_map(static fn (Training $t) => $t->getDate(), $done));
        $historyDays  = (int) $earliest->diff($today)->days;

        // The acute:chronic ratio is noise with a short history or a near-zero base.
        $acwr = $historyDays >= 28 && $tss28 / 4 >= 50 ? $tss7 / ($tss28 / 4) : null;

        $upcoming7 = array_filter($upcoming, static fn (Training $t) => $t->getDate() < $today->modify('+7 days'));
        $planned7  = array_sum(array_map(static fn (Training $t) => (float) $t->getTss(), $upcoming7));

        $event = $nextEvent ? $this->analyzeEvent($done, $upcoming, $nextEvent, $today, $ctl, $tsb) : null;

        $zone = $this->tsbZone($tsb);

        return [
            'hasData' => true,
            'verdict' => $this->verdict($tsb, $acwr, $streak, $sinceLast, $event),
            'zone'    => $zone,
            'metrics' => [
                $this->rampMetric($ramp),
                $this->acwrMetric($acwr, $tss7),
                $this->monotonyMetric($monotony),
                $this->consistencyMetric($daysActive, $streak, $sinceLast),
            ],
            'status'  => $this->statusItems($ctl, $atl, $tsb, $zone, $tss7, $tss28, $historyDays, $overdueCount),
            'plan'    => $this->planItems($upcoming, $planned7, $tss7, $ctl, $event),
            'types'   => $this->typeDistribution($done, $today),
            'event'   => $event,
            'weeks'   => $this->weeks($done, $upcoming, $today, $nextEvent),
        ];
    }

    // ── Event projection ────────────────────────────────────────────────

    private function analyzeEvent(array $done, array $upcoming, Event $event, \DateTimeImmutable $today, float $ctl, float $tsb): array
    {
        $date   = $event->getDate();
        $daysTo = (int) $today->diff($date)->days;

        $beforeEvent = array_filter($upcoming, static fn (Training $t) => $t->getDate() < $date);
        $plannedTss  = array_sum(array_map(static fn (Training $t) => (float) $t->getTss(), $beforeEvent));
        $lastPlanned = $beforeEvent ? max(array_map(static fn (Training $t) => $t->getDate(), $beforeEvent)) : null;

        $proj     = $this->pmc->calculate(array_merge($done, $beforeEvent), $today, $date);
        $raceDay  = end($proj);
        $noPlan   = $this->pmc->calculate($done, $date, $date)[0];

        // Worst form and steepest weekly ramp along the planned build.
        $minTsb  = min(array_column($proj, 'tsb'));
        $maxRamp = null;
        for ($i = 7, $n = count($proj); $i < $n; $i++) {
            $r = $proj[$i]['ctl'] - $proj[$i - 7]['ctl'];
            $maxRamp = $maxRamp === null ? $r : max($maxRamp, $r);
        }

        $phase = match (true) {
            $daysTo === 0 => ['Dia da prova', 'Hoje é dia de executar. Aquecimento curto, ritmo planejado, hidratação e confiança.'],
            $daysTo <= 3  => ['Reta final', 'Só ativação: sessões curtas com alguns tiros leves. Nada de buscar fitness agora.'],
            $daysTo <= 14 => ['Polimento (taper)', 'Reduza o volume 40–60% mantendo um pouco de intensidade, para a fadiga baixar sem perder fitness.'],
            $daysTo <= 42 => ['Construção', 'Fase de treinos específicos para a prova: é aqui que o fitness (CTL) deve subir.'],
            default       => ['Base', 'Tempo para construir volume aeróbico de forma progressiva e consistente.'],
        };

        $items = [];
        $raceTsb = $raceDay['tsb'];
        $ctlDelta = $raceDay['ctl'] - $ctl;

        if ($daysTo > 0) {
            if ($raceTsb < -10) {
                $items[] = ['danger', sprintf('Com o plano atual você chega à prova com TSB %s — cansado. Reduza a carga nos últimos 7–10 dias antes do evento.', $this->signed($raceTsb))];
            } elseif ($raceTsb < self::RACE_TSB_MIN) {
                $items[] = ['warn', sprintf('TSB projetado no dia da prova: %s. Ainda um pouco abaixo do ideal (+5 a +25); alivie mais a última semana.', $this->signed($raceTsb))];
            } elseif ($raceTsb <= self::RACE_TSB_MAX) {
                $items[] = ['good', sprintf('TSB projetado no dia da prova: %s — dentro da faixa ideal (+5 a +25). Você deve chegar descansado e em forma.', $this->signed($raceTsb))];
            } else {
                $items[] = ['warn', sprintf('TSB projetado no dia da prova: %s — descanso em excesso. O fitness vai cair; mantenha alguns estímulos até perto do evento.', $this->signed($raceTsb))];
            }

            if ($daysTo > 14) {
                if ($ctlDelta < 0) {
                    $items[] = ['warn', sprintf('O CTL cai de %s para %s até a prova: o planejado é insuficiente para ganhar fitness.', $this->num($ctl), $this->num($raceDay['ctl']))];
                } elseif ($ctlDelta < $daysTo / 7 * 2) {
                    $items[] = ['info', sprintf('CTL sobe pouco até a prova (%s → %s). Se a prova é prioridade, há espaço para mais carga.', $this->num($ctl), $this->num($raceDay['ctl']))];
                } else {
                    $items[] = ['good', sprintf('CTL projetado sobe de %s para %s até a prova — boa progressão.', $this->num($ctl), $this->num($raceDay['ctl']))];
                }
            } elseif ($ctl > 0 && $ctlDelta / $ctl < -0.15) {
                $items[] = ['warn', sprintf('Polimento agressivo: o CTL cai %d%% até a prova. Perda acima de ~10–15%% costuma custar desempenho.', (int) round(-$ctlDelta / $ctl * 100))];
            }

            if ($maxRamp !== null && $maxRamp > 8) {
                $items[] = ['danger', sprintf('Em algum momento do plano o CTL sobe %s/semana — acima de 8 aumenta muito o risco de lesão e overtraining.', $this->num($maxRamp))];
            }
            if ($minTsb < -30) {
                $items[] = ['danger', sprintf('O TSB projetado chega a %s antes da prova: bloco pesado demais. Insira dias de recuperação.', $this->signed($minTsb))];
            }

            if (empty($beforeEvent)) {
                $items[] = ['warn', sprintf('Nenhum treino planejado até a prova. Só com descanso você chegaria com CTL %s e TSB %s.', $this->num($noPlan['ctl']), $this->signed($noPlan['tsb']))];
            } elseif ($lastPlanned !== null && (int) $lastPlanned->diff($date)->days > 10 && $daysTo > 10) {
                $items[] = ['info', sprintf('O plano termina em %s, %d dias antes da prova. Planeje o restante para uma projeção mais fiel.', $lastPlanned->format('d/m'), (int) $lastPlanned->diff($date)->days)];
            }
        }

        return [
            'name'       => $event->getName(),
            'date'       => $date,
            'color'      => $event->getColor(),
            'daysTo'     => $daysTo,
            'phase'      => $phase[0],
            'phaseText'  => $phase[1],
            'raceCtl'    => $raceDay['ctl'],
            'raceAtl'    => $raceDay['atl'],
            'raceTsb'    => $raceTsb,
            'todayTsb'   => $tsb,
            'plannedTss' => $plannedTss,
            'items'      => $items,
        ];
    }

    // ── Today's recommendation ──────────────────────────────────────────

    private function verdict(float $tsb, ?float $acwr, int $streak, int $sinceLast, ?array $event): array
    {
        $daysTo = $event['daysTo'] ?? null;

        return match (true) {
            $daysTo === 0 => ['good', 'Dia de prova!', 'Confie no treino feito. Aquecimento leve e execute o plano de prova.'],
            $daysTo !== null && $daysTo <= 2 => ['info', 'Descanse ou faça só ativação', 'Faltam ' . $daysTo . ' dia(s) para a prova: sessão curta e leve, com 3–4 acelerações, ou descanso total.'],
            $tsb < -30 || ($acwr !== null && $acwr > 1.5 && $tsb < -10) => ['danger', 'Descanse', 'Fadiga muito acima do seu fitness. Faça 1–2 dias de descanso ou treino regenerativo bem leve antes de voltar a carregar.'],
            $streak >= 6 => ['warn', 'Hora de um dia de descanso', "Você treinou {$streak} dias seguidos. Um dia off ajuda a absorver a carga e reduzir risco de lesão."],
            $daysTo !== null && $daysTo <= 14 && $tsb < -10 => ['warn', 'Comece a aliviar', 'A prova está próxima e a fadiga ainda está alta. Reduza o volume e mantenha só estímulos curtos de intensidade.'],
            $tsb < -10 => ['good', 'Pode treinar — zona produtiva', 'Fadiga controlada e fitness subindo. Siga o plano, mas intercale dias leves entre os fortes.'],
            $sinceLast >= 5 || $tsb > 25 => ['info', 'Retome os treinos', 'Você está muito descansado e o fitness começa a cair. Volte gradualmente com sessões moderadas.'],
            $tsb >= 5 => ['good', 'Bom momento para um treino forte', 'Você está descansado: aproveite para um treino-chave (intervalado, longão ou teste).'],
            default => ['neutral', 'Treino normal', 'Carga e recuperação equilibradas. Siga o planejado.'],
        };
    }

    // ── Metrics ─────────────────────────────────────────────────────────

    private function rampMetric(float $ramp): array
    {
        [$tone, $hint] = match (true) {
            $ramp < 0    => ['info', 'Fitness caindo'],
            $ramp < 3    => ['neutral', 'Manutenção'],
            $ramp <= 7   => ['good', 'Progressão saudável (3–7)'],
            $ramp <= 10  => ['warn', 'Agressivo — monitore'],
            default      => ['danger', 'Alto risco de lesão'],
        };

        return ['label' => 'Ramp rate (CTL/semana)', 'value' => $this->signed($ramp), 'hint' => $hint, 'tone' => $tone];
    }

    private function acwrMetric(?float $acwr, float $tss7): array
    {
        if ($acwr === null) {
            return ['label' => 'Carga aguda : crônica', 'value' => '—', 'hint' => 'Histórico ou carga insuficiente para calcular', 'tone' => 'neutral'];
        }

        [$tone, $hint] = match (true) {
            $acwr < 0.8  => ['info', 'Semana abaixo do habitual'],
            $acwr <= 1.3 => ['good', 'Faixa segura (0,8–1,3)'],
            $acwr <= 1.5 => ['warn', 'Pico de carga'],
            default      => ['danger', 'Salto de carga perigoso'],
        };

        return [
            'label' => 'Carga aguda : crônica',
            'value' => number_format($acwr, 2, ',', '.'),
            'hint'  => $hint . ' · ' . $this->num($tss7, 0) . ' TSS em 7d',
            'tone'  => $tone,
        ];
    }

    private function monotonyMetric(?float $monotony): array
    {
        if ($monotony === null) {
            return ['label' => 'Monotonia (7d)', 'value' => '—', 'hint' => 'Sem treinos nos últimos 7 dias', 'tone' => 'neutral'];
        }

        [$tone, $hint] = match (true) {
            $monotony < 1.5 => ['good', 'Boa variação de carga'],
            $monotony < 2.0 => ['warn', 'Pouca variação'],
            default         => ['danger', 'Monótono — alterne forte/leve'],
        };

        return ['label' => 'Monotonia (7d)', 'value' => number_format($monotony, 2, ',', '.'), 'hint' => $hint, 'tone' => $tone];
    }

    private function consistencyMetric(int $daysActive, int $streak, int $sinceLast): array
    {
        $perWeek = $daysActive / 4;
        [$tone, $hint] = match (true) {
            $perWeek >= 3 => ['good', 'Consistente'],
            $perWeek >= 2 => ['neutral', 'Regular'],
            default       => ['warn', 'Pouca frequência'],
        };

        $extra = $sinceLast === 0 ? 'treinou hoje' : ($sinceLast === 1 ? 'último treino ontem' : "último treino há {$sinceLast} dias");

        return [
            'label' => 'Dias treinados (28d)',
            'value' => (string) $daysActive,
            'hint'  => sprintf('%s · %s/sem · %s', $hint, number_format($perWeek, 1, ',', '.'), $extra),
            'tone'  => $tone,
        ];
    }

    // ── Descriptive sections ────────────────────────────────────────────

    private function statusItems(float $ctl, float $atl, float $tsb, array $zone, float $tss7, float $tss28, int $historyDays, int $overdue): array
    {
        $items = [];

        $items[] = [$zone['tone'], sprintf('Forma (TSB %s): %s — %s', $this->signed($tsb), $zone['label'], $zone['text'])];

        $avgWeek = $tss28 / 4;
        if ($avgWeek >= 50) {
            $diff = ($tss7 - $avgWeek) / $avgWeek * 100;
            $items[] = [
                abs($diff) <= 30 ? 'neutral' : ($diff > 0 ? 'warn' : 'info'),
                sprintf('Últimos 7 dias: %s TSS, %s%d%% em relação à média semanal das últimas 4 semanas (%s).',
                    $this->num($tss7, 0), $diff >= 0 ? '+' : '', (int) round($diff), $this->num($avgWeek, 0)),
            ];
        }

        $maintenance = $ctl * 7;
        $items[] = ['neutral', sprintf('Para manter o fitness atual (CTL %s) são necessários ~%s TSS por semana.', $this->num($ctl), $this->num($maintenance, 0))];

        if ($atl > $ctl * 1.5 && $ctl >= 20) {
            $items[] = ['warn', sprintf('Fadiga (ATL %s) está %d%% acima do fitness. Bom para estimular adaptação, mas não sustente por muitos dias.', $this->num($atl), (int) round(($atl / $ctl - 1) * 100))];
        }

        if ($historyDays < 42) {
            $items[] = ['info', sprintf('Histórico de apenas %d dia(s): o CTL ainda está convergindo e tende a subestimar seu fitness real.', $historyDays)];
        }
        if ($overdue > 0) {
            $items[] = ['warn', sprintf('%d treino(s) planejado(s) com data passada não foram marcados como realizados — conclua ou exclua para a análise ficar correta.', $overdue)];
        }

        return $items;
    }

    private function planItems(array $upcoming, float $planned7, float $tss7, float $ctl, ?array $event): array
    {
        if (empty($upcoming)) {
            return [['info', 'Nenhum treino planejado. Planeje a próxima semana para ver a projeção no gráfico e nesta análise.']];
        }

        $items = [];
        [$lo, $hi] = $this->weeklyTargetRange($ctl);
        $tapering = $event !== null && $event['daysTo'] <= 14;

        $text = sprintf('Próximos 7 dias: %s TSS planejado (últimos 7 dias: %s).', $this->num($planned7, 0), $this->num($tss7, 0));

        if ($tapering) {
            $ratio = $tss7 > 0 ? $planned7 / $tss7 : 0;
            $tone = $ratio <= 0.8 ? 'good' : 'warn';
            $text .= $ratio <= 0.8
                ? ' Redução adequada para o polimento.'
                : ' Para o polimento, a carga deveria estar caindo em relação à semana anterior.';
        } elseif ($planned7 > $hi * 1.25) {
            $tone = 'danger';
            $text .= sprintf(' Muito puxado: acima de %s TSS o fitness sobe rápido demais (>8/sem).', $this->num($hi * 1.25, 0));
        } elseif ($planned7 > $hi) {
            $tone = 'warn';
            $text .= ' Um pouco acima da progressão recomendada — garanta dias leves e sono.';
        } elseif ($planned7 >= $lo) {
            $tone = 'good';
            $text .= ' Dentro da faixa de progressão saudável.';
        } elseif ($planned7 >= $ctl * 7 * 0.9) {
            $tone = 'neutral';
            $text .= ' Suficiente para manter o fitness, mas sem ganho relevante.';
        } else {
            $tone = 'info';
            $text .= ' Abaixo da manutenção: semana de recuperação ou plano incompleto?';
        }
        $items[] = [$tone, $text];

        if (!$tapering) {
            $items[] = ['neutral', sprintf('Faixa sugerida para ganhar %d–%d de CTL na semana: %s–%s TSS.', (int) self::RAMP_MIN, (int) self::RAMP_MAX, $this->num($lo, 0), $this->num($hi, 0))];
        }

        return $items;
    }

    /** @return array<int, array{name: string, color: string, tss: float, minutes: int, sessions: int, pct: float}> */
    private function typeDistribution(array $done, \DateTimeImmutable $today): array
    {
        $from = $today->modify('-27 days');
        $byType = [];
        foreach ($done as $t) {
            if ($t->getDate() < $from || $t->getDate() > $today) {
                continue;
            }
            $type = $t->getTrainingType();
            $key = $type->getId();
            $byType[$key] ??= ['name' => $type->getName(), 'color' => $type->getColor(), 'tss' => 0.0, 'minutes' => 0, 'sessions' => 0];
            $byType[$key]['tss'] += (float) $t->getTss();
            $byType[$key]['minutes'] += $t->getDurationMinutes();
            $byType[$key]['sessions']++;
        }

        $total = array_sum(array_column($byType, 'tss')) ?: 1;
        foreach ($byType as &$row) {
            $row['pct'] = $row['tss'] / $total * 100;
        }
        unset($row);
        usort($byType, static fn ($a, $b) => $b['tss'] <=> $a['tss']);

        return $byType;
    }

    /** Weekly TSS: last 4 weeks done + upcoming weeks until the event (max 8). */
    private function weeks(array $done, array $upcoming, \DateTimeImmutable $today, ?Event $event): array
    {
        $monday = $today->modify('monday this week');
        $start = $monday->modify('-4 weeks');
        $end = $monday->modify('+1 week');
        if ($event !== null) {
            $end = max($end, $event->getDate()->modify('monday this week')->modify('+1 week'));
        }
        $end = min($end, $monday->modify('+8 weeks'));

        $weeks = [];
        for ($w = $start; $w < $end; $w = $w->modify('+1 week')) {
            $weeks[$w->format('Y-m-d')] = [
                'start'   => $w,
                'done'    => 0.0,
                'planned' => 0.0,
                'minutes' => 0,
                'current' => $w == $monday,
                'event'   => $event !== null && $event->getDate() >= $w && $event->getDate() < $w->modify('+1 week'),
            ];
        }

        foreach ([[$done, 'done'], [$upcoming, 'planned']] as [$list, $field]) {
            foreach ($list as $t) {
                $key = $t->getDate()->modify('monday this week')->format('Y-m-d');
                if (isset($weeks[$key])) {
                    $weeks[$key][$field] += (float) $t->getTss();
                    $weeks[$key]['minutes'] += $t->getDurationMinutes();
                }
            }
        }

        $max = max(array_map(static fn ($w) => $w['done'] + $w['planned'], $weeks)) ?: 1;
        foreach ($weeks as &$w) {
            $w['donePct'] = $w['done'] / $max * 100;
            $w['plannedPct'] = $w['planned'] / $max * 100;
        }
        unset($w);

        return array_values($weeks);
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    private function tsbZone(float $tsb): array
    {
        return match (true) {
            $tsb > 25   => ['tone' => 'info', 'label' => 'Transição', 'text' => 'muito descansado; sem estímulo o fitness começa a cair.'],
            $tsb >= 5   => ['tone' => 'good', 'label' => 'Fresco', 'text' => 'pronto para competir ou fazer um treino-chave.'],
            $tsb >= -10 => ['tone' => 'neutral', 'label' => 'Neutro', 'text' => 'carga e recuperação em equilíbrio.'],
            $tsb >= -30 => ['tone' => 'good', 'label' => 'Zona produtiva', 'text' => 'fadiga suficiente para gerar adaptação.'],
            default     => ['tone' => 'danger', 'label' => 'Sobrecarga', 'text' => 'risco alto de overtraining, doença ou lesão.'],
        };
    }

    /**
     * Weekly TSS needed to raise CTL by RAMP_MIN..RAMP_MAX in 7 days,
     * assuming the load is spread evenly across the week.
     *
     * @return array{0: float, 1: float}
     */
    private function weeklyTargetRange(float $ctl): array
    {
        $decay = M_E ** (-7 / PMCService::CTL_DAYS);
        $weekly = static fn (float $gain) => ($ctl + $gain - $ctl * $decay) / (1 - $decay) * 7;

        return [$weekly(self::RAMP_MIN), $weekly(self::RAMP_MAX)];
    }

    /** Foster monotony: mean daily load / standard deviation. */
    private function monotony(array $days): ?float
    {
        $mean = array_sum($days) / count($days);
        if ($mean <= 0) {
            return null;
        }
        $var = array_sum(array_map(static fn ($v) => ($v - $mean) ** 2, $days)) / count($days);
        $sd = sqrt($var);

        return $sd > 0 ? $mean / $sd : 3.0;
    }

    /** Consecutive training days ending today (or yesterday if today is still empty). */
    private function streak(array $daily): int
    {
        $i = count($daily) - 1;
        if ($daily[$i] <= 0) {
            $i--;
        }
        $n = 0;
        for (; $i >= 0 && $daily[$i] > 0; $i--) {
            $n++;
        }

        return $n;
    }

    private function daysSinceLast(array $daily): int
    {
        for ($i = count($daily) - 1, $d = 0; $i >= 0; $i--, $d++) {
            if ($daily[$i] > 0) {
                return $d;
            }
        }

        return count($daily);
    }

    private function num(float $v, int $dec = 1): string
    {
        return number_format($v, $dec, ',', '.');
    }

    private function signed(float $v): string
    {
        return ($v > 0 ? '+' : '') . $this->num($v);
    }
}

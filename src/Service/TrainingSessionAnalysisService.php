<?php

namespace App\Service;

use App\Entity\Event;
use App\Entity\Training;

/**
 * Descriptive analysis of a single session: intensity, load relative to
 * fitness, form going in and coming out, how it compares with past sessions
 * of the same type, and its effect on the next event.
 *
 * Items carry a tone (good | neutral | info | warn | danger).
 */
class TrainingSessionAnalysisService
{
    private const WINDOW_BEFORE = 21;
    private const WINDOW_AFTER  = 14;

    public function __construct(private readonly PMCService $pmc)
    {
    }

    /**
     * @param Training[] $allTrainings  full user history, planned included
     * @param Event[]    $events        all user events
     */
    public function analyze(Training $training, array $allTrainings, array $events, \DateTimeImmutable $today): array
    {
        $date = $training->getDate();
        $tss  = (float) $training->getTss();
        $if   = (float) $training->getTrainingType()->getIntensityFactor();

        // Load the athlete actually carries: done sessions plus planned ones not yet overdue.
        // The analysed session is always included, even if it is an overdue plan.
        $series = array_values(array_filter(
            $allTrainings,
            static fn (Training $t) => $t === $training || !$t->isPlanned() || $t->getDate() >= $today,
        ));
        $without = array_values(array_filter($series, static fn (Training $t) => $t !== $training));

        $window = $this->pmc->calculate($series, $date->modify('-' . self::WINDOW_BEFORE . ' days'), $date->modify('+' . self::WINDOW_AFTER . ' days'));
        $idx    = self::WINDOW_BEFORE;
        $pre    = $window[$idx - 1];
        $day    = $window[$idx];
        $next   = $window[$idx + 1];

        $preCtl = $pre['ctl'];
        $preTsb = $day['tsb']; // form entering the day
        $ratio  = $preCtl >= 10 ? $tss / $preCtl : null;
        $prevDayTss = $pre['tss'];
        $dayTss = $day['tss'];

        $nextEvent = $this->nextEvent($events, $date);
        $prevEvent = $this->previousEvent($events, $date);
        $daysToEvent   = $nextEvent ? (int) $date->diff($nextEvent->getDate())->days : null;
        $daysFromEvent = $prevEvent ? (int) $prevEvent->getDate()->diff($date)->days : null;

        $intensity = $this->intensityZone($if);
        $loadCat   = $this->loadCategory($tss);
        $same      = $this->sameType($training, $allTrainings);

        return [
            'planned'   => $training->isPlanned(),
            'intensity' => $intensity,
            'load'      => $loadCat,
            'relative'  => $this->relativeLoad($ratio, $preCtl),
            'pace'      => $this->pace($training->getDistanceMeters(), $training->getDurationMinutes()),
            'pmc'       => [
                'preCtl'  => $preCtl,
                'preAtl'  => $pre['atl'],
                'preTsb'  => $preTsb,
                'postCtl' => $day['ctl'],
                'postAtl' => $day['atl'],
                'nextTsb' => $next['tsb'],
                'dayTss'  => $dayTss,
            ],
            'insights'  => $this->insights($training, $tss, $if, $ratio, $preTsb, $prevDayTss, $preCtl, $dayTss, $daysToEvent, $daysFromEvent, $nextEvent, $prevEvent, $same),
            'same'      => $same,
            'week'      => $this->week($series, $training),
            'event'     => $nextEvent ? $this->eventImpact($series, $without, $nextEvent, $daysToEvent) : null,
            'window'    => $window,
            'nav'       => $this->neighbours($training, $allTrainings),
        ];
    }

    // ── Classification ──────────────────────────────────────────────────

    private function intensityZone(float $if): array
    {
        return match (true) {
            $if < 0.75 => ['label' => 'Recuperação', 'text' => 'Esforço muito leve, promove circulação e recuperação ativa.', 'tone' => 'info'],
            $if < 0.85 => ['label' => 'Endurance (Z2)', 'text' => 'Base aeróbica: melhora eficiência e resistência com baixo custo de recuperação.', 'tone' => 'good'],
            $if < 0.95 => ['label' => 'Tempo', 'text' => 'Ritmo sustentado moderado-forte. Bom para resistência muscular, cansa mais que Z2.', 'tone' => 'neutral'],
            $if < 1.05 => ['label' => 'Limiar', 'text' => 'Perto do limiar: estímulo forte para elevar o ritmo sustentável. Exige recuperação.', 'tone' => 'warn'],
            default    => ['label' => 'VO2máx / Anaeróbico', 'text' => 'Alta intensidade: desenvolve potência e capacidade máxima. Alto custo de recuperação.', 'tone' => 'danger'],
        };
    }

    private function loadCategory(float $tss): array
    {
        return match (true) {
            $tss < 150 => ['label' => 'Baixa', 'text' => 'Recuperação geralmente completa até o dia seguinte.', 'tone' => 'good', 'hours' => '< 24h'],
            $tss < 300 => ['label' => 'Moderada', 'text' => 'Alguma fadiga no dia seguinte; recuperado em cerca de 2 dias.', 'tone' => 'neutral', 'hours' => '24–48h'],
            $tss < 450 => ['label' => 'Alta', 'text' => 'Fadiga residual por 2 dias ou mais.', 'tone' => 'warn', 'hours' => '48–72h'],
            default    => ['label' => 'Muito alta', 'text' => 'Fadiga por vários dias; planeje recuperação.', 'tone' => 'danger', 'hours' => '> 72h'],
        };
    }

    private function relativeLoad(?float $ratio, float $ctl): array
    {
        if ($ratio === null) {
            return ['label' => '—', 'text' => 'Fitness (CTL) ainda baixo para comparar a sessão com sua carga habitual.', 'tone' => 'neutral', 'ratio' => null];
        }

        [$label, $text, $tone] = match (true) {
            $ratio >= 2.0 => ['Sessão grande', 'Mais que o dobro da sua carga diária média — estímulo bem acima do habitual.', 'warn'],
            $ratio >= 1.0 => ['Sessão-chave', 'Acima da sua carga diária média: é o tipo de sessão que faz o fitness subir.', 'good'],
            $ratio >= 0.5 => ['Moderada', 'Próxima da sua carga diária média; ajuda a manter o fitness.', 'neutral'],
            default       => ['Leve', 'Bem abaixo da sua carga média — sessão de recuperação ou complemento.', 'info'],
        };

        return ['label' => $label, 'text' => sprintf('%s (%s× o CTL de %s)', $text, $this->num($ratio, 2), $this->num($ctl)), 'tone' => $tone, 'ratio' => $ratio];
    }

    private function pace(int $meters, int $minutes): ?array
    {
        if ($meters <= 0 || $minutes <= 0) {
            return null;
        }
        $secPerKm = $minutes * 60 / ($meters / 1000);
        $kmh      = $meters / 1000 / ($minutes / 60);
        // Slow enough to be swimming: per-100m pace reads naturally there.
        [$unit, $scale] = $this->paceUnit($kmh);

        return ['secPerKm' => $secPerKm, 'pace' => $this->formatPace($secPerKm * $scale), 'unit' => $unit, 'kmh' => $kmh];
    }

    // ── Insights ────────────────────────────────────────────────────────

    private function insights(
        Training $training, float $tss, float $if, ?float $ratio, float $preTsb, float $prevDayTss, float $preCtl, float $dayTss,
        ?int $daysToEvent, ?int $daysFromEvent, ?Event $nextEvent, ?Event $prevEvent, array $same,
    ): array {
        $items = [];
        $hard  = $if >= 0.95 || ($ratio !== null && $ratio >= 1.5);
        $easy  = $if < 0.8 && ($ratio === null || $ratio < 1.0);
        $verb  = $training->isPlanned() ? 'está planejada' : 'foi feita';

        // Form going in.
        if ($preTsb < -25 && $hard) {
            $items[] = ['danger', sprintf('Sessão forte que %s com fadiga alta (TSB %s). A qualidade tende a cair e o risco de lesão aumenta — considere trocar por algo leve.', $verb, $this->signed($preTsb))];
        } elseif ($preTsb < -25 && $easy) {
            $items[] = ['good', sprintf('Boa escolha: sessão leve num momento de fadiga alta (TSB %s) ajuda a recuperar.', $this->signed($preTsb))];
        } elseif ($preTsb >= 5 && $hard) {
            $items[] = ['good', sprintf('Sessão forte com forma positiva (TSB %s) — momento ideal para um treino-chave.', $this->signed($preTsb))];
        } elseif ($preTsb >= 5 && $ratio !== null && $ratio < 0.5 && ($daysToEvent === null || $daysToEvent > 7)) {
            $items[] = ['info', sprintf('Você estava descansado (TSB %s): daria para aproveitar com uma sessão mais forte.', $this->signed($preTsb))];
        } elseif ($preTsb >= -25 && $preTsb < -10) {
            $items[] = ['neutral', sprintf('%s em zona produtiva (TSB %s): fadiga controlada, boa para gerar adaptação.', $training->isPlanned() ? 'Planejada' : 'Feita', $this->signed($preTsb))];
        }

        // Back-to-back hard days.
        if ($preCtl >= 10 && $prevDayTss >= $preCtl * 1.5 && $ratio !== null && $ratio >= 1.5) {
            $items[] = ['warn', sprintf('Dois dias fortes seguidos (véspera: %s TSS). Intercalar com um dia leve melhora a absorção.', $this->num($prevDayTss, 0))];
        }
        if ($dayTss > $tss + 0.5) {
            $items[] = ['neutral', sprintf('Houve outras sessões no mesmo dia: carga total do dia %s TSS.', $this->num($dayTss, 0))];
        }

        // Event context.
        if ($nextEvent !== null && $daysToEvent !== null) {
            if ($daysToEvent === 0) {
                $items[] = ['info', sprintf('Esta sessão é no dia do evento "%s".', $nextEvent->getName())];
            } elseif ($daysToEvent <= 3 && ($hard || $tss >= 100)) {
                $items[] = ['danger', sprintf('Faltam %d dia(s) para "%s": sessão pesada demais para a reta final. Prefira só ativação curta.', $daysToEvent, $nextEvent->getName())];
            } elseif ($daysToEvent <= 3) {
                $items[] = ['good', sprintf('Sessão leve a %d dia(s) de "%s" — adequada para a reta final.', $daysToEvent, $nextEvent->getName())];
            } elseif ($daysToEvent <= 14 && $ratio !== null && $ratio >= 1.5 && $training->getDurationMinutes() >= 90) {
                $items[] = ['warn', sprintf('Em pleno polimento (%d dias para "%s"), sessão longa. No taper corte volume e mantenha intensidade curta.', $daysToEvent, $nextEvent->getName())];
            } elseif ($daysToEvent <= 14) {
                $items[] = ['neutral', sprintf('Dentro do polimento: %d dias para "%s".', $daysToEvent, $nextEvent->getName())];
            }
        }
        if ($prevEvent !== null && $daysFromEvent !== null && $daysFromEvent >= 1 && $daysFromEvent <= 4) {
            $items[] = $hard
                ? ['warn', sprintf('Apenas %d dia(s) após "%s": sessão intensa cedo demais. Os primeiros dias pós-prova pedem recuperação.', $daysFromEvent, $prevEvent->getName())]
                : ['good', sprintf('Recuperação pós-prova (%d dia(s) após "%s") — intensidade adequada.', $daysFromEvent, $prevEvent->getName())];
        }

        // Same-type comparison.
        if ($same['count'] >= 2) {
            $avgTss = $same['avgTss'];
            if ($avgTss > 0) {
                $d = ($tss - $avgTss) / $avgTss * 100;
                if (abs($d) >= 25) {
                    $items[] = [$d > 0 ? 'info' : 'neutral', sprintf('%s%d%% de carga em relação à sua média neste tipo (%s TSS).', $d > 0 ? '+' : '', (int) round($d), $this->num($avgTss, 0))];
                }
            }
            if ($same['avgPace'] !== null && $training->getDistanceMeters() > 0) {
                $pace = $this->pace($training->getDistanceMeters(), $training->getDurationMinutes());
                [$unit, $scale] = $this->paceUnit($pace['kmh']);
                $diff = ($pace['secPerKm'] - $same['avgPace']) * $scale;
                $avg  = $this->formatPace($same['avgPace'] * $scale) . $unit;
                if (abs($diff) / ($same['avgPace'] * $scale) >= 0.02) {
                    $items[] = $diff < 0
                        ? ['good', sprintf('Ritmo %s%s mais rápido que sua média neste tipo (%s).', $this->formatPace(-$diff), $unit, $avg)]
                        : ['info', sprintf('Ritmo %s%s mais lento que sua média neste tipo (%s).', $this->formatPace($diff), $unit, $avg)];
                }
            }
            foreach ($same['records'] as $record) {
                $items[] = ['good', $record];
            }
        } elseif ($same['count'] === 0) {
            $items[] = ['info', $training->isPlanned()
                ? 'Ainda não há sessões realizadas deste tipo para comparar.'
                : 'Primeira sessão realizada deste tipo — ainda sem base de comparação.'];
        }

        return $items;
    }

    // ── Comparisons ─────────────────────────────────────────────────────

    private function sameType(Training $training, array $all): array
    {
        $typeId = $training->getTrainingType()->getId();
        $others = array_values(array_filter(
            $all,
            static fn (Training $t) => !$t->isPlanned() && $t !== $training && $t->getTrainingType()->getId() === $typeId,
        ));

        $count = count($others);
        $withDist = array_filter($others, static fn (Training $t) => $t->getDistanceMeters() > 0);

        $records = [];
        if (!$training->isPlanned() && $count >= 2) {
            $checks = [
                ['getDurationMinutes', 'Sessão mais longa já registrada neste tipo.'],
                ['getDistanceMeters', 'Maior distância já registrada neste tipo.'],
            ];
            foreach ($checks as [$getter, $label]) {
                $max = max(array_map(static fn (Training $t) => $t->$getter(), $others));
                if ($training->$getter() > 0 && $training->$getter() > $max) {
                    $records[] = '🏅 ' . $label;
                }
            }
        }

        // Last sessions of this type, this one included, newest first.
        $recent = array_merge($others, $training->isPlanned() ? [] : [$training]);
        usort($recent, static fn (Training $a, Training $b) => [$b->getDate(), $b->getId()] <=> [$a->getDate(), $a->getId()]);

        return [
            'count'       => $count,
            'avgTss'      => $count ? array_sum(array_map(static fn (Training $t) => (float) $t->getTss(), $others)) / $count : 0.0,
            'avgDuration' => $count ? array_sum(array_map(static fn (Training $t) => $t->getDurationMinutes(), $others)) / $count : 0.0,
            'avgDistance' => $withDist ? array_sum(array_map(static fn (Training $t) => $t->getDistanceMeters(), $withDist)) / count($withDist) : null,
            'avgPace'     => $withDist
                ? array_sum(array_map(static fn (Training $t) => $t->getDurationMinutes() * 60, $withDist))
                    / (array_sum(array_map(static fn (Training $t) => $t->getDistanceMeters(), $withDist)) / 1000)
                : null,
            'records'     => $records,
            'recent'      => array_map(fn (Training $t) => [
                'training' => $t,
                'pace'     => ($p = $this->pace($t->getDistanceMeters(), $t->getDurationMinutes())) ? $p['pace'] . $p['unit'] : null,
                'current'  => $t === $training,
            ], array_slice($recent, 0, 8)),
        ];
    }

    private function week(array $series, Training $training): array
    {
        $start = $training->getDate()->modify('monday this week');
        $end   = $start->modify('+7 days');
        $inWeek = array_filter($series, static fn (Training $t) => $t->getDate() >= $start && $t->getDate() < $end);
        $total = array_sum(array_map(static fn (Training $t) => (float) $t->getTss(), $inWeek));

        return [
            'start'    => $start,
            'tss'      => $total,
            'sessions' => count($inWeek),
            'minutes'  => array_sum(array_map(static fn (Training $t) => $t->getDurationMinutes(), $inWeek)),
            'share'    => $total > 0 ? (float) $training->getTss() / $total * 100 : 0.0,
        ];
    }

    private function eventImpact(array $series, array $without, Event $event, int $daysTo): array
    {
        $date = $event->getDate();
        $with = $this->pmc->calculate($series, $date, $date)[0];
        $wo   = $this->pmc->calculate($without, $date, $date)[0];

        return [
            'name'   => $event->getName(),
            'date'   => $date,
            'color'  => $event->getColor(),
            'daysTo' => $daysTo,
            'ctl'    => $with['ctl'] - $wo['ctl'],
            'tsb'    => $with['tsb'] - $wo['tsb'],
            'raceTsb' => $with['tsb'],
        ];
    }

    /** @return array{prev: ?Training, next: ?Training} */
    private function neighbours(Training $training, array $all): array
    {
        usort($all, static fn (Training $a, Training $b) => [$a->getDate(), $a->getId()] <=> [$b->getDate(), $b->getId()]);
        $i = array_search($training, $all, true);

        return [
            'prev' => $i !== false && $i > 0 ? $all[$i - 1] : null,
            'next' => $i !== false && $i < count($all) - 1 ? $all[$i + 1] : null,
        ];
    }

    private function nextEvent(array $events, \DateTimeImmutable $date): ?Event
    {
        $future = array_filter($events, static fn (Event $e) => $e->getDate() >= $date);
        usort($future, static fn (Event $a, Event $b) => $a->getDate() <=> $b->getDate());

        return $future[0] ?? null;
    }

    private function previousEvent(array $events, \DateTimeImmutable $date): ?Event
    {
        $past = array_filter($events, static fn (Event $e) => $e->getDate() < $date);
        usort($past, static fn (Event $a, Event $b) => $b->getDate() <=> $a->getDate());

        return $past[0] ?? null;
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    /** @return array{0: string, 1: float} unit label and factor applied to sec/km */
    private function paceUnit(float $kmh): array
    {
        return $kmh < 4.5 ? ['/100m', 0.1] : ['/km', 1.0];
    }

    private function formatPace(float $sec): string
    {
        $sec = (int) round($sec);

        return sprintf('%d:%02d', intdiv($sec, 60), $sec % 60);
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

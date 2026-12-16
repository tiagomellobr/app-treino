<?php

namespace App\Service;

use App\Entity\Training;

/**
 * Performance Management Chart based on the fitness-fatigue (supercompensation) model.
 *
 * CTL (Chronic Training Load / Fitness)  — 42-day exponential weighted avg
 * ATL (Acute Training Load  / Fatigue)   — 7-day  exponential weighted avg
 * TSB (Training Stress Balance / Form)   = CTL(yesterday) - ATL(yesterday)
 *
 * TSS per session = (durationMinutes × IF²) / 60 × 100
 * where IF = TrainingType.intensityFactor
 */
class PMCService
{
    public const CTL_DAYS = 42;
    public const ATL_DAYS = 7;

    private const CTL_FACTOR = M_E ** (-1 / self::CTL_DAYS);
    private const ATL_FACTOR = M_E ** (-1 / self::ATL_DAYS);

    /**
     * Calculate PMC for a display range.
     *
     * Pass the full Training history so CTL/ATL converge correctly before
     * the display window starts. Returns one entry per calendar day in
     * [$displayStart, $displayEnd].
     *
     * @param Training[] $allTrainings  Full history, any order
     * @return array<int, array{date: string, tss: float, ctl: float, atl: float, tsb: float}>
     */
    public function calculate(
        array $allTrainings,
        \DateTimeImmutable $displayStart,
        \DateTimeImmutable $displayEnd,
    ): array {
        if (empty($allTrainings)) {
            return $this->emptyRange($displayStart, $displayEnd);
        }

        $tssByDate = [];
        $earliestDate = null;

        foreach ($allTrainings as $training) {
            $key = $training->getDate()->format('Y-m-d');
            $tssByDate[$key] = ($tssByDate[$key] ?? 0.0) + (float) $training->getTss();

            if ($earliestDate === null || $training->getDate() < $earliestDate) {
                $earliestDate = $training->getDate();
            }
        }

        $ctl = 0.0;
        $atl = 0.0;
        $current = min($earliestDate, $displayStart);
        $result = [];

        while ($current <= $displayEnd) {
            $key = $current->format('Y-m-d');
            $tss = $tssByDate[$key] ?? 0.0;

            $tsb = $ctl - $atl;

            $ctl = $ctl * self::CTL_FACTOR + $tss * (1 - self::CTL_FACTOR);
            $atl = $atl * self::ATL_FACTOR + $tss * (1 - self::ATL_FACTOR);

            if ($current >= $displayStart) {
                $result[] = [
                    'date' => $key,
                    'tss'  => round($tss, 1),
                    'ctl'  => round($ctl, 1),
                    'atl'  => round($atl, 1),
                    'tsb'  => round($tsb, 1),
                ];
            }

            $current = $current->modify('+1 day');
        }

        return $result;
    }

    /**
     * Returns the latest CTL/ATL/TSB values (today's snapshot).
     *
     * @param Training[] $allTrainings
     * @return array{ctl: float, atl: float, tsb: float}
     */
    public function getCurrentStats(array $allTrainings): array
    {
        if (empty($allTrainings)) {
            return ['ctl' => 0.0, 'atl' => 0.0, 'tsb' => 0.0];
        }

        $today = new \DateTimeImmutable('today');
        $data = $this->calculate($allTrainings, $today, $today);

        return $data[0] ?? ['ctl' => 0.0, 'atl' => 0.0, 'tsb' => 0.0];
    }

    /** @return array<int, array{date: string, tss: float, ctl: float, atl: float, tsb: float}> */
    private function emptyRange(\DateTimeImmutable $start, \DateTimeImmutable $end): array
    {
        $result = [];
        $current = $start;
        while ($current <= $end) {
            $result[] = ['date' => $current->format('Y-m-d'), 'tss' => 0.0, 'ctl' => 0.0, 'atl' => 0.0, 'tsb' => 0.0];
            $current = $current->modify('+1 day');
        }
        return $result;
    }
}

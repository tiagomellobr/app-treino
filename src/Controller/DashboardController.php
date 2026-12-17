<?php

namespace App\Controller;

use App\Entity\Training;
use App\Repository\EventRepository;
use App\Repository\TrainingRepository;
use App\Service\PMCService;
use App\Service\TrainingAnalysisService;
use Symfony\Bundle\FrameworkBundle\Controller\AbstractController;
use Symfony\Component\HttpFoundation\Request;
use Symfony\Component\HttpFoundation\Response;
use Symfony\Component\Routing\Attribute\Route;
use Symfony\Component\Security\Http\Attribute\IsGranted;
use Symfony\UX\Chartjs\Builder\ChartBuilderInterface;
use Symfony\UX\Chartjs\Model\Chart;

#[IsGranted('ROLE_USER')]
class DashboardController extends AbstractController
{
    #[Route('/', name: 'app_home')]
    #[Route('/dashboard', name: 'app_dashboard')]
    public function index(
        Request $request,
        TrainingRepository $trainingRepository,
        EventRepository $eventRepository,
        PMCService $pmcService,
        TrainingAnalysisService $analysisService,
        ChartBuilderInterface $chartBuilder,
    ): Response {
        $user  = $this->getUser();
        $today = new \DateTimeImmutable('today');

        if ($request->query->has('end')) {
            try { $endDate = new \DateTimeImmutable($request->query->getString('end')); } catch (\Exception) {}
        }
        $allTrainings = $trainingRepository->findAllByUser($user);
        $done         = array_filter($allTrainings, static fn (Training $t) => !$t->isPlanned());
        // Overdue planned sessions never happened, so they are left out of the projection.
        $upcoming     = array_filter($allTrainings, static fn (Training $t) => $t->isPlanned() && $t->getDate() >= $today);

        if (!isset($endDate)) {
            $latestEvent = $eventRepository->findLatestFutureByUser($user);
            $horizon = array_map(static fn (Training $t) => $t->getDate(), $upcoming);
            if ($latestEvent !== null) {
                $horizon[] = $latestEvent->getDate();
            }
            $endDate = $horizon ? max($horizon)->modify('+1 day') : $today;
        }

        if ($request->query->has('start')) {
            try { $startDate = new \DateTimeImmutable($request->query->getString('start')); } catch (\Exception) {}
        }
        $startDate ??= $endDate->modify('-90 days');
        $pmcData      = $pmcService->calculate($done, $startDate, $endDate);
        $projected    = $pmcService->calculate(array_merge($done, $upcoming), $startDate, $endDate);
        $stats        = $pmcService->getCurrentStats($done);
        $events       = $eventRepository->findByUserInRange($user, $startDate, $endDate);

        $annotations = [];
        foreach ($events as $event) {
            $annotations['event-' . $event->getId()] = [
                'type'        => 'line',
                'xMin'        => $event->getDate()->format('Y-m-d'),
                'xMax'        => $event->getDate()->format('Y-m-d'),
                'borderColor' => $event->getColor(),
                'borderWidth' => 2,
                'borderDash'  => [6, 3],
                'label'       => [
                    'display'  => true,
                    'content'  => $event->getName(),
                    'position' => 'start',
                    'color'    => $event->getColor(),
                    'font'     => ['size' => 11],
                ],
            ];
        }

        // Actual lines stop today; projected lines start yesterday so both connect.
        $todayKey     = $today->format('Y-m-d');
        $yesterdayKey = $today->modify('-1 day')->format('Y-m-d');
        $actual = static fn (string $metric) => array_map(
            static fn (array $day) => $day['date'] <= $todayKey ? $day[$metric] : null,
            $pmcData,
        );
        $forecast = static fn (string $metric) => array_map(
            static fn (array $day) => $day['date'] >= $yesterdayKey ? $day[$metric] : null,
            $projected,
        );
        $line = static fn (string $label, array $data, string $color, array $extra = []) => $extra + [
            'label'           => $label,
            'data'            => $data,
            'borderColor'     => $color,
            'backgroundColor' => $color,
            'fill'            => false,
            'tension'         => 0.4,
            'pointRadius'     => 0,
        ];

        $datasets = [
            $line('CTL — Fitness', $actual('ctl'), '#3B82F6', ['fill' => true, 'backgroundColor' => 'rgba(59,130,246,0.12)']),
            $line('ATL — Fadiga', $actual('atl'), '#EF4444', ['fill' => true, 'backgroundColor' => 'rgba(239,68,68,0.12)']),
            $line('TSB — Forma', $actual('tsb'), '#10B981', ['borderDash' => [5, 3]]),
        ];
        if ($upcoming) {
            $dashed = ['borderDash' => [2, 3]];
            $datasets[] = $line('CTL planejado', $forecast('ctl'), '#8B5CF6', $dashed);
            $datasets[] = $line('ATL planejado', $forecast('atl'), '#F59E0B', $dashed);
            $datasets[] = $line('TSB planejado', $forecast('tsb'), '#64748B', $dashed);
        }

        $chart = $chartBuilder->createChart(Chart::TYPE_LINE);
        $chart->setData([
            'labels'   => array_column($pmcData, 'date'),
            'datasets' => $datasets,
        ]);
        $chart->setOptions([
            'responsive'  => true,
            'interaction' => ['mode' => 'index', 'intersect' => false],
            'plugins'     => [
                'legend'     => ['position' => 'top'],
                'tooltip'    => ['mode' => 'index'],
                'annotation' => ['annotations' => $annotations],
            ],
            'scales' => [
                'x' => ['ticks' => ['maxTicksLimit' => 10]],
                'y' => ['title' => ['display' => true, 'text' => 'Carga (TSS)']],
            ],
        ]);

        $recentTrainings = $trainingRepository->findRecentDoneByUser($user, limit: 10);

        $overdueCount = count(array_filter($allTrainings, static fn (Training $t) => $t->isPlanned() && $t->getDate() < $today));
        $analysis = $analysisService->analyze(
            $done,
            $upcoming,
            $overdueCount,
            $eventRepository->findNextFutureByUser($user),
            $today,
        );

        return $this->render('dashboard/index.html.twig', [
            'chart'           => $chart,
            'pmcData'         => $pmcData,
            'startDate'       => $startDate,
            'endDate'         => $endDate,
            'recentTrainings' => $recentTrainings,
            'stats'           => $stats,
            'events'          => $events,
            'analysis'        => $analysis,
        ]);
    }
}

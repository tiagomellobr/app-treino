<?php

namespace App\Controller;

use App\Repository\EventRepository;
use App\Repository\TrainingRepository;
use App\Service\PMCService;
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
        ChartBuilderInterface $chartBuilder,
    ): Response {
        $user  = $this->getUser();
        $today = new \DateTimeImmutable('today');

        if ($request->query->has('end')) {
            try { $endDate = new \DateTimeImmutable($request->query->getString('end')); } catch (\Exception) {}
        }
        if (!isset($endDate)) {
            $latestEvent = $eventRepository->findLatestFutureByUser($user);
            $endDate = $latestEvent !== null
                ? $latestEvent->getDate()->modify('+1 day')
                : $today;
        }

        if ($request->query->has('start')) {
            try { $startDate = new \DateTimeImmutable($request->query->getString('start')); } catch (\Exception) {}
        }
        $startDate ??= $endDate->modify('-90 days');
        $allTrainings = $trainingRepository->findAllByUser($user);
        $pmcData      = $pmcService->calculate($allTrainings, $startDate, $endDate);
        $stats        = $pmcService->getCurrentStats($allTrainings);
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

        $chart = $chartBuilder->createChart(Chart::TYPE_LINE);
        $chart->setData([
            'labels'   => array_column($pmcData, 'date'),
            'datasets' => [
                [
                    'label'           => 'CTL — Fitness',
                    'data'            => array_column($pmcData, 'ctl'),
                    'borderColor'     => '#3B82F6',
                    'backgroundColor' => 'rgba(59,130,246,0.12)',
                    'fill'            => true,
                    'tension'         => 0.4,
                    'pointRadius'     => 0,
                ],
                [
                    'label'           => 'ATL — Fadiga',
                    'data'            => array_column($pmcData, 'atl'),
                    'borderColor'     => '#EF4444',
                    'backgroundColor' => 'rgba(239,68,68,0.12)',
                    'fill'            => true,
                    'tension'         => 0.4,
                    'pointRadius'     => 0,
                ],
                [
                    'label'           => 'TSB — Forma',
                    'data'            => array_column($pmcData, 'tsb'),
                    'borderColor'     => '#10B981',
                    'backgroundColor' => 'rgba(16,185,129,0.0)',
                    'fill'            => false,
                    'tension'         => 0.4,
                    'pointRadius'     => 0,
                    'borderDash'      => [5, 3],
                ],
            ],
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

        $recentTrainings = $trainingRepository->findByUser($user, limit: 10);

        return $this->render('dashboard/index.html.twig', [
            'chart'           => $chart,
            'pmcData'         => $pmcData,
            'startDate'       => $startDate,
            'endDate'         => $endDate,
            'recentTrainings' => $recentTrainings,
            'stats'           => $stats,
            'events'          => $events,
        ]);
    }
}

<?php

namespace App\Controller;

use App\Entity\Training;
use App\Form\TrainingFormType;
use App\Repository\EventRepository;
use App\Repository\TrainingRepository;
use App\Service\TrainingSessionAnalysisService;
use Doctrine\ORM\EntityManagerInterface;
use Symfony\Bundle\FrameworkBundle\Controller\AbstractController;
use Symfony\Component\HttpFoundation\Request;
use Symfony\Component\HttpFoundation\Response;
use Symfony\Component\Routing\Attribute\Route;
use Symfony\Component\Security\Http\Attribute\IsGranted;
use Symfony\UX\Chartjs\Builder\ChartBuilderInterface;
use Symfony\UX\Chartjs\Model\Chart;

#[IsGranted('ROLE_USER')]
#[Route('/trainings', name: 'app_training_')]
class TrainingController extends AbstractController
{
    #[Route('', name: 'index')]
    public function index(Request $request, TrainingRepository $repo): Response
    {
        $page     = max(1, $request->query->getInt('page', 1));
        $limit    = 20;
        $offset   = ($page - 1) * $limit;

        $all      = $repo->findByUser($this->getUser(), limit: 9999);
        $total    = count($all);
        $trainings = array_slice($all, $offset, $limit);

        return $this->render('training/index.html.twig', [
            'trainings' => $trainings,
            'total'     => $total,
            'page'      => $page,
            'pages'     => max(1, (int) ceil($total / $limit)),
        ]);
    }

    #[Route('/new', name: 'new', methods: ['GET', 'POST'])]
    public function new(Request $request, EntityManagerInterface $em): Response
    {
        $training = new Training();
        $training->setDate(new \DateTimeImmutable('today'));

        $form = $this->createForm(TrainingFormType::class, $training, ['user' => $this->getUser()]);
        $form->handleRequest($request);

        if ($form->isSubmitted() && $form->isValid()) {
            $training->setUser($this->getUser());
            $em->persist($training);
            $em->flush();

            $this->addFlash('success', sprintf($training->isPlanned() ? 'Treino planejado. TSS previsto: %.1f' : 'Treino registrado. TSS: %.1f', (float) $training->getTss()));
            return $this->redirectToRoute('app_training_index');
        }

        return $this->render('training/new.html.twig', ['form' => $form]);
    }

    #[Route('/{id}', name: 'show', methods: ['GET'])]
    public function show(
        int $id,
        TrainingRepository $repo,
        EventRepository $eventRepository,
        TrainingSessionAnalysisService $analysisService,
        ChartBuilderInterface $chartBuilder,
    ): Response {
        $user     = $this->getUser();
        $training = $repo->findOneByUserAndId($user, $id);
        if (!$training) {
            throw $this->createNotFoundException();
        }

        $analysis = $analysisService->analyze(
            $training,
            $repo->findAllByUser($user),
            $eventRepository->findByUser($user),
            new \DateTimeImmutable('today'),
        );

        return $this->render('training/show.html.twig', [
            'training' => $training,
            'analysis' => $analysis,
            'chart'    => $this->windowChart($chartBuilder, $analysis['window'], $training),
        ]);
    }

    /** PMC around the session, with the session day marked. */
    private function windowChart(ChartBuilderInterface $chartBuilder, array $window, Training $training): Chart
    {
        $line = static fn (string $label, string $metric, string $color, array $extra = []) => $extra + [
            'type'            => 'line',
            'label'           => $label,
            'data'            => array_column($window, $metric),
            'borderColor'     => $color,
            'backgroundColor' => $color,
            'fill'            => false,
            'tension'         => 0.4,
            'pointRadius'     => 0,
            'yAxisID'         => 'y',
        ];
        $dayKey = $training->getDate()->format('Y-m-d');

        $chart = $chartBuilder->createChart(Chart::TYPE_BAR);
        $chart->setData([
            'labels'   => array_column($window, 'date'),
            'datasets' => [
                $line('CTL — Fitness', 'ctl', '#3B82F6'),
                $line('ATL — Fadiga', 'atl', '#EF4444'),
                $line('TSB — Forma', 'tsb', '#10B981', ['borderDash' => [5, 3]]),
                [
                    'type'            => 'bar',
                    'label'           => 'TSS do dia',
                    'data'            => array_column($window, 'tss'),
                    'backgroundColor' => array_map(
                        static fn (array $d) => $d['date'] === $dayKey ? $training->getTrainingType()->getColor() : 'rgba(148,163,184,0.35)',
                        $window,
                    ),
                    'yAxisID'         => 'y1',
                ],
            ],
        ]);
        $chart->setOptions([
            'responsive'  => true,
            'interaction' => ['mode' => 'index', 'intersect' => false],
            'plugins'     => [
                'legend'     => ['position' => 'top'],
                'annotation' => ['annotations' => ['session' => [
                    'type'        => 'line',
                    'xMin'        => $dayKey,
                    'xMax'        => $dayKey,
                    'borderColor' => '#111827',
                    'borderWidth' => 1,
                    'borderDash'  => [4, 3],
                    'label'       => ['display' => true, 'content' => 'Este treino', 'position' => 'start', 'font' => ['size' => 11]],
                ]]],
            ],
            'scales' => [
                'x'  => ['ticks' => ['maxTicksLimit' => 8]],
                'y'  => ['position' => 'left', 'title' => ['display' => true, 'text' => 'CTL / ATL / TSB']],
                'y1' => ['position' => 'right', 'beginAtZero' => true, 'grid' => ['drawOnChartArea' => false], 'title' => ['display' => true, 'text' => 'TSS']],
            ],
        ]);

        return $chart;
    }

    #[Route('/{id}/edit', name: 'edit', methods: ['GET', 'POST'])]
    public function edit(int $id, Request $request, EntityManagerInterface $em, TrainingRepository $repo): Response
    {
        $training = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$training) {
            throw $this->createNotFoundException();
        }

        $form = $this->createForm(TrainingFormType::class, $training, ['user' => $this->getUser()]);
        $form->handleRequest($request);

        if ($form->isSubmitted() && $form->isValid()) {
            $em->flush();
            $this->addFlash('success', sprintf('Treino atualizado. TSS: %.1f', (float) $training->getTss()));
            return $this->redirectToRoute('app_training_index');
        }

        return $this->render('training/edit.html.twig', [
            'form'     => $form,
            'training' => $training,
        ]);
    }

    #[Route('/{id}/complete', name: 'complete', methods: ['POST'])]
    public function complete(int $id, Request $request, EntityManagerInterface $em, TrainingRepository $repo): Response
    {
        $training = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$training) {
            throw $this->createNotFoundException();
        }

        if ($this->isCsrfTokenValid('complete-training-' . $id, $request->request->getString('_token'))
            && $training->getDate() <= new \DateTimeImmutable('today')) {
            $training->setPlanned(false);
            $em->flush();
            $this->addFlash('success', 'Treino marcado como realizado.');
        }

        return $this->redirectToRoute('app_training_index');
    }

    #[Route('/{id}/delete', name: 'delete', methods: ['POST'])]
    public function delete(int $id, Request $request, EntityManagerInterface $em, TrainingRepository $repo): Response
    {
        $training = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$training) {
            throw $this->createNotFoundException();
        }

        if ($this->isCsrfTokenValid('delete-training-' . $id, $request->request->getString('_token'))) {
            $em->remove($training);
            $em->flush();
            $this->addFlash('success', 'Treino removido.');
        }

        return $this->redirectToRoute('app_training_index');
    }
}

<?php

namespace App\Controller;

use App\Entity\Training;
use App\Repository\EventRepository;
use App\Repository\TrainingRepository;
use App\Repository\TrainingTypeRepository;
use App\Service\DataExportService;
use Symfony\Bundle\FrameworkBundle\Controller\AbstractController;
use Symfony\Component\HttpFoundation\Response;
use Symfony\Component\HttpFoundation\ResponseHeaderBag;
use Symfony\Component\Routing\Attribute\Route;
use Symfony\Component\Security\Http\Attribute\IsGranted;

#[IsGranted('ROLE_USER')]
#[Route('/export', name: 'app_export_')]
class ExportController extends AbstractController
{
    #[Route('', name: 'index', methods: ['GET'])]
    public function index(
        TrainingRepository $trainings,
        TrainingTypeRepository $trainingTypes,
        EventRepository $events,
    ): Response {
        $user = $this->getUser();
        $all  = $trainings->findAllByUser($user);
        $done = array_filter($all, static fn (Training $t) => !$t->isPlanned());

        return $this->render('export/index.html.twig', [
            'trainingCount' => count($all),
            'doneCount'     => count($done),
            'plannedCount'  => count($all) - count($done),
            'typeCount'     => count($trainingTypes->findByUser($user)),
            'eventCount'    => count($events->findByUser($user)),
            'firstDate'     => $all ? min(array_map(static fn (Training $t) => $t->getDate(), $all)) : null,
            'lastDate'      => $all ? max(array_map(static fn (Training $t) => $t->getDate(), $all)) : null,
        ]);
    }

    #[Route('/download', name: 'download', methods: ['GET'])]
    public function download(DataExportService $exporter): Response
    {
        $json = $exporter->encode($exporter->export($this->getUser()));

        $response = new Response($json, Response::HTTP_OK, ['Content-Type' => 'application/json']);
        $response->headers->set(
            'Content-Disposition',
            $response->headers->makeDisposition(
                ResponseHeaderBag::DISPOSITION_ATTACHMENT,
                $exporter->filename(),
            ),
        );

        return $response;
    }
}

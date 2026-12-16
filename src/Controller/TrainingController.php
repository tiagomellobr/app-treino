<?php

namespace App\Controller;

use App\Entity\Training;
use App\Form\TrainingFormType;
use App\Repository\TrainingRepository;
use Doctrine\ORM\EntityManagerInterface;
use Symfony\Bundle\FrameworkBundle\Controller\AbstractController;
use Symfony\Component\HttpFoundation\Request;
use Symfony\Component\HttpFoundation\Response;
use Symfony\Component\Routing\Attribute\Route;
use Symfony\Component\Security\Http\Attribute\IsGranted;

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
    public function show(int $id, TrainingRepository $repo): Response
    {
        $training = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$training) {
            throw $this->createNotFoundException();
        }

        return $this->render('training/show.html.twig', ['training' => $training]);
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
